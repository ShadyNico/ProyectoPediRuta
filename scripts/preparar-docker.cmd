@echo off
REM Abre Docker, levanta PostgreSQL y RabbitMQ y crea las bases de los servicios.
REM La primera vez descarga la imagen de RabbitMQ (necesita internet).
cd /d "%~dp0.."
docker info >nul 2>&1
if not errorlevel 1 goto listo
echo    Abriendo Docker Desktop (puede tardar un minuto)...
start "" "C:\Program Files\Docker\Docker\Docker Desktop.exe"
set /a N=0
:esperar
timeout /t 3 /nobreak >nul
set /a N+=1
docker info >nul 2>&1
if not errorlevel 1 goto listo
if %N% LSS 60 goto esperar
echo    Docker no arranco en 3 minutos.
exit /b 1
:listo
docker compose up -d --wait
if errorlevel 1 (
  echo    No se pudo levantar Docker. Si dice "port is already allocated", otro proyecto usa
  echo    el puerto 5432 ^(por ejemplo ellich-main^): detenlo en Docker Desktop y repite.
  exit /b 1
)
REM Cada servicio tiene su propia base. Si ya existe, no pasa nada.
docker exec pediruta-db createdb -U pediruta pediruta_despacho >nul 2>&1
docker exec pediruta-db createdb -U pediruta pediruta_notificaciones >nul 2>&1
exit /b 0
