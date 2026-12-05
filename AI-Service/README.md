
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

## Request Format

```json
{
  "response_language": "en",
  "business_data": {
    "revenue": 100000,
    "cost": 70000,
    "profit": 30000
  }
}
```

Supported languages:

- `en`
- `ar`

The business_data object must contain aggregated business information
and must not contain customer personal information.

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
