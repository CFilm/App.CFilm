@echo off
chcp 65001 >nul
cls
echo ==========================================================
echo   Renovando enlaces inactivos en los 4 servidores de Streamtape...
echo ==========================================================
echo.

py scripts/streamtape_remote_upload.py --file inactivos.txt
if %errorlevel% neq 0 (
    python scripts/streamtape_remote_upload.py --file inactivos.txt
)
if %errorlevel% neq 0 (
    python3 scripts/streamtape_remote_upload.py --file inactivos.txt
)

echo.
echo ==========================================================
echo   Proceso finalizado con exito.
echo ==========================================================
pause
