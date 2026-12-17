@echo off
title CFilm - Renovacion Automatica de Streamtape
color 0B
echo ==================================================
echo   Iniciando Renovacion Automatica de Inactive Videos
echo ==================================================
echo.

set "INACTIVOS_PATH=%~dp0inactivos.txt"
if exist "%INACTIVOS_PATH%" (
    echo [*] Detectado archivo inactivos.txt en: %INACTIVOS_PATH%
    echo [*] Procesando enlaces guardados...
    echo.

    where py >nul 2>&1
    if %errorlevel% == 0 (
        py scripts/streamtape_remote_upload.py --file inactivos.txt
        goto END
    )

    where python >nul 2>&1
    if %errorlevel% == 0 (
        python scripts/streamtape_remote_upload.py --file inactivos.txt
        goto END
    )

    where python3 >nul 2>&1
    if %errorlevel% == 0 (
        python3 scripts/streamtape_remote_upload.py --file inactivos.txt
        goto END
    )

    echo.
    echo [ERROR] Python no esta instalado o no se encuentra en el PATH del sistema.
    echo Por favor instala Python desde https://www.python.org/ y asegurate de marcar "Add python.exe to PATH".
) else (
    echo [!] No se encontro el archivo inactivos.txt en la raiz del proyecto.
)

:END
echo.
echo ==================================================
echo   Proceso finalizado.
echo ==================================================
pause
