@echo off
REM PediRuta - Corre TODAS las pruebas y guarda los resultados en pruebas-resultados\
REM   1. Pruebas automaticas de los tres servicios (mvn test)
REM   2. Compilacion del frontend
REM   3. Docker (PostgreSQL y RabbitMQ)
REM   4. Los tres servicios de verdad
REM   5. Seguridad (Sprint 4) y servicios distribuidos con fallos provocados (Sprint 5)
REM Al terminar apaga los servicios de prueba. Uso: doble clic (cierra antes PediRuta).
cd /d "%~dp0"
title PediRuta - Pruebas
set "RES=%~dp0pruebas-resultados"
if not exist "%RES%" mkdir "%RES%"
del /q "%RES%\*.txt" >nul 2>&1
echo EN CURSO %date% %time% > "%RES%\estado.txt"
set "R_PED=-"
set "R_DES=-"
set "R_NOT=-"
set "R_NPM=-"
set "R_EXP=-"
set "R_SEG=-"
set "R_SRV=-"

netstat -ano | findstr /r ":808[012] " | findstr "LISTENING" >nul
if errorlevel 1 goto libres
echo PediRuta ya esta corriendo. Cierra sus ventanas y vuelve a intentar.
set "R_SEG=puertos-ocupados"
goto final
:libres

set "MVN=mvn"
where mvn >nul 2>&1
if not errorlevel 1 goto mavenListo
set "MVN=C:\Program Files\JetBrains\IntelliJ IDEA 2026.2.3\plugins\maven-plugin\lib\maven3\bin\mvn.cmd"
:mavenListo

echo == 1/5 Pruebas automaticas ==
pushd backend
call "%MVN%" -B clean test > "%RES%\1a-pedidos.txt" 2>&1
set "R_PED=%errorlevel%"
popd
echo    Pedidos: %R_PED%
pushd servicio-despacho
call "%MVN%" -B clean test > "%RES%\1b-despacho.txt" 2>&1
set "R_DES=%errorlevel%"
popd
echo    Despacho: %R_DES%
pushd servicio-notificaciones
call "%MVN%" -B clean test > "%RES%\1c-notificaciones.txt" 2>&1
set "R_NOT=%errorlevel%"
popd
echo    Notificaciones: %R_NOT%   (0 = todo bien)

echo == 2/5 Compilando el frontend ==
pushd frontend
call npm run build > "%RES%\2-frontend.txt" 2>&1
set "R_NPM=%errorlevel%"
popd
echo    resultado: %R_NPM%

if not "%R_PED%%R_DES%%R_NOT%"=="000" goto final

echo == 2b/5 Experimento de rutas: 1000 viajes ==
java -cp servicio-despacho\target\classes ec.pediruta.rutas.ExperimentoRutas 1000 "%RES%\experimento" > "%RES%\2b-experimento.txt" 2>&1
set "R_EXP=%errorlevel%"
echo    resultado: %R_EXP% (0 = las tres rutas coinciden siempre)

echo == 3/5 Docker ==
call scripts\preparar-docker.cmd > "%RES%\3-docker.txt" 2>&1
if errorlevel 1 (
  set "R_SEG=sin-docker"
  goto final
)

echo == 4/5 Los tres servicios ==
start "Pedidos (prueba)" /min /d "%~dp0backend" cmd /c ""%MVN%" -q -DskipTests spring-boot:run > "%RES%\4a-pedidos.txt" 2>&1"
start "Despacho (prueba)" /min /d "%~dp0servicio-despacho" cmd /c ""%MVN%" -q -DskipTests spring-boot:run > "%RES%\4b-despacho.txt" 2>&1"
start "Notificaciones (prueba)" /min /d "%~dp0servicio-notificaciones" cmd /c ""%MVN%" -q -DskipTests spring-boot:run > "%RES%\4c-notificaciones.txt" 2>&1"
set /a N=0
:esperar
timeout /t 3 /nobreak >nul
set /a N+=1
if %N% GEQ 60 (
  set "R_SEG=servicios-no-arrancaron"
  goto apagar
)
curl -s -f http://localhost:8080/actuator/health >nul 2>&1
if errorlevel 1 goto esperar
curl -s -f http://localhost:8081/actuator/health >nul 2>&1
if errorlevel 1 goto esperar
curl -s -f http://localhost:8082/actuator/health >nul 2>&1
if errorlevel 1 goto esperar
echo    listos

echo == 5/5 Pruebas contra el sistema real (la de servicios tarda unos 3 minutos) ==
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\prueba-seguridad.ps1" -Salida "%RES%\5a-seguridad.txt"
set "R_SEG=%errorlevel%"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\prueba-servicios.ps1" -Salida "%RES%\5b-servicios.txt"
set "R_SRV=%errorlevel%"

:apagar
echo Apagando los servicios de prueba...
for /f "tokens=5" %%p in ('netstat -ano ^| findstr /r ":808[012] " ^| findstr "LISTENING"') do taskkill /F /PID %%p >nul 2>&1

:final
echo FIN pedidos=%R_PED% despacho=%R_DES% notificaciones=%R_NOT% npm=%R_NPM% experimento=%R_EXP% seguridad=%R_SEG% servicios=%R_SRV% %date% %time% > "%RES%\estado.txt"
echo.
echo  Pedidos %R_PED%  Despacho %R_DES%  Notificaciones %R_NOT%  Frontend %R_NPM%  Experimento %R_EXP%  Seguridad %R_SEG%  Servicios %R_SRV%
echo  (0 = todo bien). Detalle en la carpeta pruebas-resultados
timeout /t 20
