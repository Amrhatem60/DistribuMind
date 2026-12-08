# Phase 2.1 isolated verification in Windows CMD

Use Node.js 22 or newer, Java 17+, Maven, Docker Desktop, Chrome and the installed AI Service virtual environment. Start each command block in its own CMD from the repository root. Use the normal service READMEs to install dependencies.

```bat
docker run --rm -d --name distribumind-phase21-verification --label distribumind.disposable=phase21 -e POSTGRES_DB=distribumind_verify -e POSTGRES_HOST_AUTH_METHOD=trust -p 127.0.0.1:55439:5432 postgres:16-alpine
```

The disposable database is local-only. Use a fresh container each run. The suite confirms the container label and port and authenticates a disposable database canary through Spring before it sends any fixture writes to the application.

```bat
cd Backend
set "SERVER_PORT=18894"
set "SERVER_ADDRESS=127.0.0.1"
set "DB_URL=jdbc:postgresql://127.0.0.1:55439/distribumind_verify"
set "DB_USERNAME=postgres"
set "DB_PASSWORD=disposable"
for /f %s in ('powershell -NoProfile -Command "[guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')"') do @set "JWT_SECRET=%s"
set "CORS_ALLOWED_ORIGINS=http://localhost:15895"
set "AI_SERVICE_BASE_URL=http://127.0.0.1:18896"
set "AI_SERVICE_TOKEN=phase21-disposable-verification-only"
mvn spring-boot:run
```

```bat
cd AI-Service
set "DEBUG="
set "ENVIRONMENT=test"
set "AI_MOCK_MODE=true"
set "AI_SERVICE_TOKEN=phase21-disposable-verification-only"
.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 18893
```

```bat
cd Frontend
set "VITE_API_BASE_URL=http://127.0.0.1:18894"
npm run build -- --outDir "%TEMP%\distribumind-phase21-ui"
npm run preview -- --host 127.0.0.1 --port 15895 --strictPort --outDir "%TEMP%\distribumind-phase21-ui"
```

```bat
"%ProgramFiles%\Google\Chrome\Application\chrome.exe" --headless=new --remote-debugging-port=19892 --user-data-dir="%TEMP%\distribumind-phase21-chrome-%RANDOM%" about:blank
```

After Spring is healthy at `http://127.0.0.1:18894/actuator/health`, run this from the root:

```bat
node verification\phase21\browser.mjs
```

The suite generates fixture passwords in memory and starts a loopback fault proxy for provider outage tests. For cleanup, stop the verification processes and run `docker stop distribumind-phase21-verification`. The named disposable database is removed by Docker automatically.
