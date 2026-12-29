@echo off
REM PediRuta - Arranca solo el servicio de Pedidos (backend, puerto 8080).
call "%~dp0iniciar-servicio.cmd" backend
