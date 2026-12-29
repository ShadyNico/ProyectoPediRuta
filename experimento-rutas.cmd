@echo off
REM PediRuta - Experimento de la investigacion: Dijkstra, A* y A* mejorado (Sprint 6).
REM Usa 1000 viajes al azar siempre iguales. Resultados en docs\experimento-rutas\
REM Cierra otros programas mientras corre: afectan a los tiempos (no a los cruces revisados).
cd /d "%~dp0"
title PediRuta - Experimento de rutas
if not exist servicio-despacho\target\classes\ec\pediruta\rutas\ExperimentoRutas.class (
  echo Primero ejecuta iniciar.cmd o probar.cmd una vez, para compilar el servicio de Despacho.
  pause
  exit /b 1
)
java -cp servicio-despacho\target\classes ec.pediruta.rutas.ExperimentoRutas 1000 docs\experimento-rutas > nul
if errorlevel 1 (
  echo Algo fallo: alguna ruta no coincide o falta el mapa de calles.
) else (
  echo Listo. Abre docs\experimento-rutas\resultados.md
)
pause
