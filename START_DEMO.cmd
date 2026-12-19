@echo off
setlocal
cd /d "%~dp0"

echo [DistribuMind] Preparing persistent academic demo...

where python >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Python is unavailable. Install Python 3 or add python.exe to PATH.
  exit /b 1
)
where java >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Java is unavailable. Add the JDK bin directory to PATH.
  exit /b 1
)
where node >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Node.js is unavailable. Add node.exe to PATH.
  exit /b 1
)
if not exist "artifacts\academic-priority\dependencies\pg16\pgsql\bin\postgres.exe" (
  echo [ERROR] PostgreSQL 16 binaries are missing from artifacts\academic-priority\dependencies\pg16\pgsql\bin
  exit /b 1
)
python -B demo_runtime.py start
if errorlevel 1 (
  echo [ERROR] Academic demo startup failed. Review artifacts\academic-demo\logs
  exit /b 1
)

start "" "http://127.0.0.1:15892/login"
echo [OK] Academic demo started at http://127.0.0.1:15892/login
echo [INFO] Logs: %CD%\artifacts\academic-demo\logs
exit /b 0
