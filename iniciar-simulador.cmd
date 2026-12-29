@echo off
REM PediRuta - Simulador GPS: 3 camiones enviando su posicion por TCP al puerto 9090.
cd /d "%~dp0"
title PediRuta - Simulador GPS
java simulador/SimuladorGps.java
pause
