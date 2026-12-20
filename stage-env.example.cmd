@echo off
rem Copy to an external local stage-env.cmd and set DISTRIBUMIND_STAGE_ENV to its path.
rem Adjust paths for the local academic machine. No credentials belong in this file.
set "DISTRIBUMIND_WORKSPACE=D:\Dev\DistribuMind-Workspace"
set "DISTRIBUMIND_PG_BIN=D:\Tools\PostgreSQL16\bin"
set "TEMP=%DISTRIBUMIND_WORKSPACE%\tmp"
set "TMP=%TEMP%"
set "TMPDIR=%TEMP%"
set "npm_config_cache=%DISTRIBUMIND_WORKSPACE%\cache\npm"
set "PIP_CACHE_DIR=%DISTRIBUMIND_WORKSPACE%\cache\pip"
set "PLAYWRIGHT_BROWSERS_PATH=%DISTRIBUMIND_WORKSPACE%\cache\playwright"
set "MAVEN_REPO_LOCAL=%DISTRIBUMIND_WORKSPACE%\cache\maven"
set "MAVEN_OPTS=-Xms32m -Xmx512m -XX:ActiveProcessorCount=2 -XX:+UseSerialGC -Djava.io.tmpdir=%TEMP%"
if not exist "%TEMP%" mkdir "%TEMP%"
exit /b 0