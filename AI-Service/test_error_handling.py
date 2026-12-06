from unittest.mock import AsyncMock, patch
from fastapi.testclient import TestClient
from app.main import app
from app.services.claude_client import (
    claude_client,
    ClaudeConfigurationError,
    ClaudeProviderError,
    ClaudeResponseError,
)


client = TestClient(app)

endpoints = [
    "/ai/explain-scenario",
    "/ai/summarize-kpis",
    "/ai/demand-insights",
]

error_cases = [
    (ClaudeConfigurationError, 503),
    (ClaudeProviderError, 502),
    (ClaudeResponseError, 502),
]

payloads = {
    "/ai/explain-scenario": {"business_data": {
        "scenarioName": "Price adjustment", "scenarioType": "PRICE_CHANGE",
        "snapshotAt": "2026-12-01T00:00:00Z", "metrics": [{"name": "Net sales",
            "baselineValue": 100, "proposedValue": 110, "absoluteDelta": 10,
            "percentageDelta": 10, "unit": "EGP"}]}},
    "/ai/summarize-kpis": {"business_data": {
        "metrics": [{"name": "Net sales", "value": 100000, "unit": "EGP"}]}},
    "/ai/demand-insights": {"business_data": {
        "from": "2026-11-01", "to": "2026-11-30", "coverageDays": 30,
        "rows": [{"productName": "Product A", "warehouseName": "Main", "totalDemand": 30,
            "averageDailyDemand": 1, "onHand": 10, "suggestedReplenishment": 20,
            "demandSource": "ISSUE_OUT movements (proxy)"}]}}
}


for endpoint in endpoints:
    for error_class, expected_status in error_cases:
        with patch.object(
            claude_client,
            "generate_text",
            new_callable=AsyncMock
        ) as mocked_generate:

            mocked_generate.side_effect = error_class(
                "Simulated error for testing"
            )

            response = client.post(
                endpoint,
                json=payloads[endpoint]
            )

            actual_status = response.status_code
            result = "PASS" if actual_status == expected_status else "FAIL"

            print(
                f"{result} | {endpoint} | "
                f"Expected: {expected_status} | "
                f"Actual: {actual_status}"
            )

            assert actual_status == expected_status, (
                f"Error in {endpoint}: "
                f"expected {expected_status}, got {actual_status}"
            )


print("\nAll centralized error handling tests passed!")
