@echo off
python "%~dp0docs\run-integration.py" all %*
exit /b %ERRORLEVEL%
