@echo off
python "%~dp0docs\run-integration.py" all %*
if errorlevel 1 exit /b %ERRORLEVEL%
echo MediLink disponible sur http://127.0.0.1:9000/api/users
exit /b 0
