@echo off
setlocal
cd /d "%~dp0"
if not defined DISTRIBUMIND_STAGE_ENV set "DISTRIBUMIND_STAGE_ENV=D:\Dev\DistribuMind-Workspace\stage-env.cmd"
if not exist "%DISTRIBUMIND_STAGE_ENV%" (
  echo [ERROR] Set DISTRIBUMIND_STAGE_ENV to a local copy of stage-env.example.cmd.
  exit /b 1
)
call "%DISTRIBUMIND_STAGE_ENV%"
if errorlevel 1 exit /b 1
if not defined DISTRIBUMIND_PG_BIN set "DISTRIBUMIND_PG_BIN=%CD%\..\DistribuMind-Priority\artifacts\academic-priority\dependencies\pg16\pgsql\bin"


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
if not exist "%DISTRIBUMIND_PG_BIN%\postgres.exe" (
  echo [ERROR] PostgreSQL 16 binaries are missing. Set DISTRIBUMIND_PG_BIN.
  exit /b 1
)
python -B demo_runtime.py start
if errorlevel 1 (
  echo [ERROR] Academic demo startup failed. Review artifacts\academic-demo\logs
  exit /b 1
)

if /i not "%~1"=="--no-open" start "" "http://127.0.0.1:15907/login"
echo [OK] Academic demo started at http://127.0.0.1:15907/login
echo [INFO] Logs: %CD%\artifacts\academic-demo\logs
exit /b 0
