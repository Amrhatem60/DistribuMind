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


where python >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Python is unavailable. Add python.exe to PATH.
  exit /b 1
)

python -B demo_runtime.py stop
if errorlevel 1 (
  echo [ERROR] Demo shutdown failed. Review artifacts\academic-demo\logs
  exit /b 1
)

echo [OK] Only processes owned by the academic demo environment were stopped.
exit /b 0
