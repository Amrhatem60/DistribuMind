
# DistribuMind AI Service

Internal AI service for the DistribuMind wholesale distribution ERP.

## Responsibilities

The AI Service provides:

- Scenario explanations
- KPI dashboard summaries
- Demand planning insights

The service explains business data calculated and prepared by the
Spring Boot backend.

It does not:

- Connect directly to PostgreSQL
- Calculate authoritative business KPIs
- Execute scenario calculations
- Approve purchasing or operational decisions
- Modify ERP operational records

## Technology

- Python
- FastAPI
- Pydantic
- Anthropic Claude API
- Uvicorn

## API Endpoints

| Method | Endpoint | Description |
|---|---|---|
| GET | `/health` | Application health |
| GET | `/ready` | Service readiness |
| POST | `/ai/explain-scenario` | Scenario explanation |
| POST | `/ai/summarize-kpis` | KPI summary |
| POST | `/ai/demand-insights` | Demand insights |
| POST | `/ai/assistant` | Explain a Spring-authorized summary snapshot for the workspace assistant |

See the [Windows CMD startup and Claude activation guide](../DISTRIBUMIND_AI_INTEGRATION_GUIDE.md). Leave mock mode enabled until the AI service has an authorized Anthropic key and model ID.

Phase 2.1 returns a structured provenance field for chat and standalone explanations. Keep FastAPI on a private interface, require an explicit shared token outside development/test, and keep prompt and response payloads out of application logs.

## Request contracts

Each route has a separate typed allowlist. Unknown fields are rejected, business payloads are limited to 100 KB, numeric values must be finite, and demand values must be non-negative. See `app/schemas/requests.py` and `API_CONTRACT.md` for the complete fields.

KPI requests use `business_data.period` (optional `{ "from": "YYYY-MM-DD", "to": "YYYY-MM-DD" }`), a non-empty list of `{ "name", "value", "unit", "comparison" }` metrics, and optional limitations.

Demand requests use `{ "from", "to", "coverageDays", "rows" }`. Rows include product/warehouse labels, total and average daily demand, on-hand quantity, suggested replenishment, and the `demandSource` explanation. ISSUE_OUT is explicitly a movement proxy, not actual sales.

Scenario requests require a name/type, snapshot timestamp, and metric comparisons containing baseline, proposed, absolute delta, and percentage delta values. The AI does not calculate those values.

Supported languages:

- `en`
- `ar`

Payloads must contain aggregated business information and must not contain customer personal information.

## Internal access

Set the same `AI_SERVICE_TOKEN` in Spring and this service in production/staging. Protected `/ai/*` routes require a Bearer token. Missing-token access is permitted only when `ENVIRONMENT` is `development` or `test`; health/readiness endpoints remain available for monitoring. Never put the provider key in the frontend.

## Tests

Install test dependency with `python -m pip install pytest`, then run `python -m pytest -q -p no:cacheprovider`. Tests mock the provider and do not make paid AI requests.

## Response Format

```json
{
  "explanation": "AI-generated explanation..."
}
```

## Error Format

```json
{
  "error": {
    "code": "AI_PROVIDER_ERROR",
    "message": "The AI provider could not process the request.",
    "details": []
  }
}
```

## Local Setup

Create and activate a virtual environment.

### Windows

```powershell
python -m venv .venv
.venv\Scripts\activate
```

Install dependencies:

```powershell
pip install -r requirements.txt
```

Run the service:

```powershell
uvicorn app.main:app --reload
```

API documentation:

http://127.0.0.1:8000/docs

## Local configuration preflight

The local configuration file is `AI-Service/.env`. It is ignored by Git; create it by copying
`AI-Service/.env.example`. The preflight never prints API keys or service tokens.

Windows CMD:

```bat
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority\AI-Service"
call .\preflight_ai_config.cmd
```

To test a specific configuration file:

```bat
call .\preflight_ai_config.cmd --env-file "D:\path\to\test\.env"
```

In mock mode:

- `AI_MOCK_MODE=true`
- Anthropic key and model may be empty.
- Mock explanations are used for offline academic demonstrations.
- In development/test mock mode, `AI_SERVICE_TOKEN` may be empty. The isolated Assistant verification configures a token in both services.

In real Anthropic mode:

1. Keep the AI service stopped until the configuration is ready.
2. Set `AI_MOCK_MODE=false` in `AI-Service/.env`.
3. Set `ANTHROPIC_API_KEY` to an authorized Anthropic key.
4. Set `ANTHROPIC_MODEL` to an account-available model ID.
5. Set `AI_SERVICE_TOKEN` to a random value. Load the same value into the Java process environment along with `AI_SERVICE_BASE_URL` pointing to the Python listener.
6. Run `call .\preflight_ai_config.cmd`.
7. Start the AI service and call `http://127.0.0.1:8000/ready`.

Do not enable real mode or call the provider endpoint without an authorized key and an approved provider test.

## Environment Variables

The service supports:

- `ANTHROPIC_API_KEY`
- `ANTHROPIC_MODEL`
- `AI_MOCK_MODE`
- `AI_REQUEST_TIMEOUT_SECONDS`
- `APP_NAME`
- `APP_VERSION`
- `ENVIRONMENT`
- `DEBUG`

During development, keep mock mode enabled.

The Anthropic API key and model can remain empty until provider
integration is ready.

Never commit `.env` or expose API keys.

## Docker

Build:

```powershell
docker build -t distribumind-ai-service .
```

Run in mock mode:

```powershell
docker run --rm -p 8000:8000 -e AI_MOCK_MODE=true distribumind-ai-service
```

## Testing

Run the API tests:

```powershell
python -m unittest test_ai_service -v
```

Run the existing error-handling tests:

```powershell
python test_error_handling.py
```

## Integration Rules

- Spring Boot is the only caller of this internal service.
- Spring Boot is responsible for database access and business calculations.
- AI receives prepared, aggregated data only.
- AI explanations must not replace calculated business results.
- Business results must remain available if the AI provider is unavailable.
- AI-generated explanations must be identified as AI-generated.
