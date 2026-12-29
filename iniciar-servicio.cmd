@echo off
REM PediRuta - Arranca UN servicio de Spring Boot sin ejecutar las pruebas.
REM Uso: iniciar-servicio.cmd backend  /  servicio-despacho  /  servicio-notificaciones
title PediRuta - %~1
cd /d "%~dp0%~1"
set "MVN=mvn"
where mvn >nul 2>&1
if not errorlevel 1 goto correr
set "MVN=C:\Program Files\JetBrains\IntelliJ IDEA 2026.2.3\plugins\maven-plugin\lib\maven3\bin\mvn.cmd"
if exist "%MVN%" goto correr
echo No encontre Maven. Ejecuta el servicio desde IntelliJ (boton verde Run).
pause
exit /b 1
:correr
call "%MVN%" -DskipTests clean spring-boot:run
pause
