# DistribuMIND Ai Assistant

The React workspace calls Spring Boot at `/api/v1/assistant/conversations`. Spring verifies the signed-in ADMIN or MANAGER, applies owner scope to every conversation operation, reads bounded ERP aggregates and calls FastAPI `POST /ai/assistant` with the internal service token. FastAPI explains the supplied context. V24 stores conversations, titles, messages, simulation flags and the verified metric cards in PostgreSQL.

| Spring request relative to the conversation endpoint | Result |
| --- | --- |
| `GET` and `POST` at the base endpoint | List the signed-in user's conversations or create a new one. |
| `GET /{id}` | Return the conversation and ordered messages. |
| `PATCH /{id}` with `{"title":"…"}` | Rename the conversation. |
| `DELETE /{id}` | Delete the conversation and its messages. |
| `POST /{id}/messages` with `{"requestId":"<UUID>","text":"…"}` | Save the question and return updated history with a reply or provider error. Reuse the ID after an uncertain transport result. Older clients can omit the ID, in which case the server generates a new one for each submission. |
| `POST /{id}/messages/{requestId}/retry` | Retry the saved request. A replay of a completed request returns its existing result. A quota rejection returns HTTP 429 and `Retry-After`. |

## Start in Windows CMD

Open three CMD windows at the repository root. The commands below assume Docker Desktop is running, Java 17 and Maven are on PATH, and Node.js and Python are installed.

Backend:

```bat
cd Backend
if not exist .env copy .env.example .env
notepad .env
docker compose up -d
mvn spring-boot:run "-Dspring-boot.run.arguments=--spring.config.import=optional:file:.env[.properties]"
```

Set a random `JWT_SECRET` of at least 32 bytes and a random `AI_SERVICE_TOKEN`. Set `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` to the PostgreSQL instance you intend to use. When reusing a running project container, use `docker compose ps` to confirm its published port, point `DB_URL` at it and skip `docker compose up -d`. Preserve the existing environment values and volume configuration. Spring applies pending Flyway migrations through V28 on startup to the configured database. Use the separate disposable setup for verification.

FastAPI:

```bat
cd AI-Service
if not exist .env copy .env.example .env
notepad .env
if not exist .venv\Scripts\python.exe py -m venv .venv
.venv\Scripts\python.exe -m pip install -r requirements.txt
set "DEBUG="
.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Before starting FastAPI, set `AI_SERVICE_TOKEN` to the value in `Backend/.env` and leave `AI_MOCK_MODE=true` for simulated explanations. Check readiness with `curl.exe -f http://127.0.0.1:8000/ready`. Check Spring with `curl.exe -f http://localhost:8080/actuator/health` if using the default backend port.

Frontend:

```bat
cd Frontend
if not exist .env copy .env.example .env
npm ci
npm run dev -- --port 5173 --strictPort
```

Open `http://localhost:5173`. If Spring uses a different port, update `VITE_API_BASE_URL` in `Frontend/.env`. If Vite uses a different origin, update `CORS_ALLOWED_ORIGINS` in `Backend/.env`. Sign in with an existing ADMIN or MANAGER to see the assistant. Public registration follows the backend's default SALES_REP role.

## Activate Claude

Edit `AI-Service/.env` with the key and a model ID available to your Anthropic account. Keep `AI_SERVICE_TOKEN` equal in both backend environments. Restart FastAPI and check `/ready`. Check an authorized chat request once to verify provider access, response latency and the simulation badge. This last step can incur usage charges.

```dotenv
AI_MOCK_MODE=false
ANTHROPIC_API_KEY=your_authorized_api_key
ANTHROPIC_MODEL=your_account_model_id
```

Keep the key in the AI service environment. Mock mode simulates the explanation while cards still use verified ERP data. Real mode surfaces provider and configuration errors. A live Anthropic request requires an authorized key and remains unverified.

## Assistant scope and controls

- Chat supports text, automatic first-question titles, rename, deletion and persisted history. Provider calls use the latest question and authorized summary context. Follow-up questions should identify the subject.
- The assistant selects from verified stock, procurement, customer, receivable, invoiced sales and delivery aggregates. Manager prompts can also report the separate issue-out and invoiced signals, and compare the baseline with the assumption-based outcomes of the owner's latest calculated What-If scenario. Period metrics use the current Cairo month unless they come from that scenario's saved baseline. Individual-record analysis remains outside the conversational context.
- The provider receives no direct database access and no record-level customer context. Questions are sent to the configured provider in real mode. The workspace shows figures from the verified snapshot and renders a limited Markdown subset as text.
- Inputs are length-bounded, replies have a response cap, and sending is rate-limited per user. Deleting a conversation removes its messages. Organization-level retention and production network policy remain open.

## Phase 2.1 behavior

The browser generates a UUID for a new question. A transport replay uses the same UUID. An explicit retry reclaims the existing failed request and retains the original user message. Usage is recorded across conversations before provider work. PostgreSQL serializes quota reservation for the account. After a provider failure or lease expiry, the owner may retry. Only the current attempt can finalize a reply, and deleted conversations cannot receive late results.

`AI_ASSISTANT_REQUEST_LIMIT`, `AI_ASSISTANT_WINDOW_SECONDS` and `AI_ASSISTANT_RETENTION_SECONDS` control quota. Defaults are six attempts per 60 seconds with one day of usage retention. Actual retries consume quota. Replaying an in-progress or completed UUID does not. Response provenance identifies simulated, Claude, and local output. Old unlabeled responses are shown with source unavailable.

See [Phase 2.1 isolated verification](verification/phase21/README.md) for the final-build browser and API suite.
