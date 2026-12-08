
# DistribuMind AI Service API Contract

## 1. Service Responsibility

The AI Service is an internal explanation layer.

It receives aggregated business data calculated and prepared
by the Spring Boot backend and returns natural-language explanations.

It must not:

- Connect to PostgreSQL.
- Calculate authoritative KPIs.
- Calculate scenario results.
- Approve operational decisions.
- Modify ERP records.
- Receive customer personal information.

Spring Boot is the only intended caller of this service.

## 2. Endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/health` | Liveness check |
| GET | `/ready` | Readiness check |
| POST | `/ai/explain-scenario` | Explain scenario results |
| POST | `/ai/summarize-kpis` | Summarize KPI results |
| POST | `/ai/demand-insights` | Explain demand planning results |
| POST | `/ai/assistant` | Explain reviewed ERP metric cards in the chat workspace |

The assistant accepts `business_data.question` (up to 1,000 characters), an inclusive `period`, up to 12 typed `metrics`, and up to six `limitations`. It returns `explanation`, `simulated` and `source` (`simulated`, `claude`, or `local`). Missing context produces a local response without a provider call. The standalone endpoints also return `source`. Missing real-mode configuration and provider failures surface as HTTP 503 and HTTP 502, respectively. Spring retains conversation authorizations and calculates figures.

## 3. Common Request Contract

All three POST endpoints use:

```json
{
  "response_language": "en",
  "business_data": {
    "example": "aggregated business data"
  }
}
```

Rules:

- `response_language` is optional.
- Default language is `en`.
- Supported values: `en`, `ar`.
- `business_data` is required.
- `business_data` must be a non-empty JSON object.
- Maximum serialized business data size: 100 KB.
- Unknown top-level request fields are rejected.
- Obvious personal-data field names are rejected.
- Do not send customer personal information.

## 4. Scenario Explanation

Endpoint:

`POST /ai/explain-scenario`

Purpose:

Explain baseline and proposed scenario results, supplied deltas,
assumptions, and limitations.

The Spring Boot backend must calculate:

- Baseline metrics.
- Proposed scenario metrics.
- Absolute deltas.
- Percentage deltas.
- Scenario assumptions.
- Snapshot timestamp.

The AI service only explains these values.

The final inner business_data schema must be agreed between
the Spring Boot and AI Service developers before integration.

Do not treat illustrative JSON examples as an approved DTO.

## 5. KPI Summary

Endpoint:

`POST /ai/summarize-kpis`

Purpose:

Generate a natural-language summary of supplied dashboard KPIs.

The backend is responsible for all KPI calculations.

Documented KPI definitions include:

- Net Sales
- Gross Profit
- Gross Margin Percentage
- Inventory Value
- Stock Cover Days
- On-time Delivery Percentage
- Receivables Overdue

The final KPI DTO and field names must be agreed with the
Spring Boot analytics implementation.

Undefined values must remain undefined, not be replaced by zero.

## 6. Demand Insights

Endpoint:

`POST /ai/demand-insights`

Purpose:

Explain the demand plan and replenishment suggestions.

The current Spring Boot DTO is `PlanningDtos.DemandPlanRow`:

- productId
- productName
- warehouseId
- warehouseName
- totalDemand
- averageDailyDemand
- onHand
- suggestedReplenishment
- from
- to
- coverageDays
- demandSource

The Spring Boot endpoint currently returns a list of DemandPlanRow.

To call the AI service, the backend should wrap the rows inside
the common request envelope, for example:

```json
{
  "response_language": "en",
  "business_data": {
    "from": "2026-11-01",
    "to": "2026-11-30",
    "coverageDays": 30,
    "rows": [
      {
        "productId": "00000000-0000-0000-0000-000000000001",
        "productName": "Sample Product",
        "warehouseId": "00000000-0000-0000-0000-000000000002",
        "warehouseName": "Main Warehouse",
        "totalDemand": 120,
        "averageDailyDemand": 4,
        "onHand": 50,
        "suggestedReplenishment": 70,
        "from": "2026-11-01",
        "to": "2026-11-30",
        "coverageDays": 30,
        "demandSource": "ISSUE_OUT stock movements (proxy for fulfilled demand; sales integration pending)"
      }
    ]
  }
}
```

Important limitation:

The current PlanningService uses ISSUE_OUT stock movements as
a proxy for fulfilled demand. Sales integration is pending.

The AI explanation must clearly communicate that this is not
confirmed sales demand.

## 7. Response Contract

All three AI POST endpoints return:

```json
{
  "explanation": "AI-generated explanation..."
}
```

The frontend must label the text as:

"AI-generated explanation"

## 8. Error Contract

Errors use:

```json
{
  "error": {
    "code": "AI_PROVIDER_ERROR",
    "message": "The AI provider could not process the request.",
    "details": []
  }
}
```

Expected status codes:

| Status | Meaning |
|---|---|
| 422 | Invalid request |
| 502 | AI provider or response failure |
| 503 | AI provider configuration unavailable |
| 500 | Unexpected internal error |

## 9. Failure and Fallback

If the AI service or Claude is unavailable:

- Spring Boot must preserve calculated business results.
- Scenario numbers must still be returned.
- KPI values must still be returned.
- Demand plan rows must still be returned.
- Explanation may be unavailable.
- The user must be able to retry explanation generation.

AI failure must not cause a business transaction to be treated
as failed if the underlying calculation succeeded.

## 10. Security and Deployment

- Keep the AI service on an internal network.
- Do not expose it as a public client-facing API.
- Do not log request business data.
- Do not log API keys or credentials.
- Keep Anthropic credentials in the AI service environment.
- Agree on internal service authentication with the backend team
  before deployment outside the local development environment.

## 11. Configuration

Supported environment variables:

- `ANTHROPIC_API_KEY`
- `ANTHROPIC_MODEL`
- `AI_MOCK_MODE`
- `AI_REQUEST_TIMEOUT_SECONDS`
- `AI_MAX_OUTPUT_TOKENS`
- `AI_MAX_RESPONSE_CHARS`

Mock Mode must remain enabled until the user configures
the real Anthropic API credentials.
