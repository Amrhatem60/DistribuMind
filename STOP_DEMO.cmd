@echo off
setlocal
cd /d "%~dp0"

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
