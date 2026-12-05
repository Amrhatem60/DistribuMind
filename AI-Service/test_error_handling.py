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

payload = {
    "business_data": {
        "revenue": 100000,
        "cost": 70000,
        "profit": 30000
    }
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
                json=payload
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
