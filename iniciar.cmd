@echo off
REM PediRuta - Arranca TODO: Docker, los 3 servicios, la pagina y el simulador GPS.
REM No ejecuta las pruebas. Uso: doble clic en este archivo.
cd /d "%~dp0"
title PediRuta - Inicio

echo == 1. Docker: PostgreSQL y RabbitMQ ==
call scripts\preparar-docker.cmd
if errorlevel 1 (
  pause
  exit /b 1
)

echo == 2. Servicios: Pedidos (8080), Despacho (8081) y Notificaciones (8082) ==
start "PediRuta - Pedidos" "%~dp0iniciar-servicio.cmd" backend
start "PediRuta - Despacho" "%~dp0iniciar-servicio.cmd" servicio-despacho
start "PediRuta - Notificaciones" "%~dp0iniciar-servicio.cmd" servicio-notificaciones

echo == 3. Pagina web (http://localhost:5173) ==
start "PediRuta - Frontend" cmd /k "cd /d "%~dp0frontend" && npm run dev"

echo Esperando a los tres servicios...
:esperar
timeout /t 3 /nobreak >nul
curl -s http://localhost:8080/actuator/health >nul 2>&1
if errorlevel 1 goto esperar
curl -s http://localhost:8081/actuator/health >nul 2>&1
if errorlevel 1 goto esperar
curl -s http://localhost:8082/actuator/health >nul 2>&1
if errorlevel 1 goto esperar
echo Servicios listos.

echo == 4. Simulador GPS (3 camiones) ==
start "PediRuta - Simulador GPS" "%~dp0iniciar-simulador.cmd"

echo == 5. Abriendo el navegador ==
start "" http://localhost:5173

echo.
echo PediRuta esta corriendo. Panel de RabbitMQ: http://localhost:15672 (pediruta / pediruta)
echo Para detenerlo cierra las ventanas de Pedidos, Despacho, Notificaciones, Frontend y Simulador.
timeout /t 10
