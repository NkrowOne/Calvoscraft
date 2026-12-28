@echo off
rem ======================================================================
rem  Instalador de CalvosCraft para Minecraft Java en Windows
rem
rem  Es texto normal: puedes leerlo entero antes de abrirlo.
rem   - Crea la carpeta %APPDATA%\.calvoscraft con los mods.
rem   - Pone Fabric y el perfil "CalvosCraft" en el lanzador oficial.
rem   - No toca tus mundos, tus mods ni tus otros perfiles.
rem   - No pide permisos de administrador ni manda ningun dato.
rem ======================================================================
setlocal
title CalvosCraft
chcp 65001 >nul
set "CALVOS_ARCHIVO=%~f0"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$t=[IO.File]::ReadAllText($env:CALVOS_ARCHIVO); & ([ScriptBlock]::Create($t.Substring($t.IndexOf('#'+'INICIO#'))))"
echo.
pause
exit /b
