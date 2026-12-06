import unittest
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

VALID_PAYLOADS = {
    "/ai/explain-scenario": {"response_language": "en", "business_data": {
        "scenarioName": "Price adjustment", "scenarioType": "PRICE_CHANGE",
        "snapshotAt": "2026-12-01T00:00:00Z", "metrics": [{"name": "Net sales",
            "baselineValue": 100, "proposedValue": 110, "absoluteDelta": 10,
            "percentageDelta": 10, "unit": "EGP"}], "assumptions": [], "limitations": []}},
    "/ai/summarize-kpis": {"response_language": "en", "business_data": {
        "metrics": [{"name": "Net sales", "value": 100000, "unit": "EGP"}], "limitations": []}},
    "/ai/demand-insights": {"response_language": "en", "business_data": {
        "from": "2026-11-01", "to": "2026-11-30", "coverageDays": 30,
        "rows": [{"productName": "Product A", "warehouseName": "Main", "totalDemand": 30,
            "averageDailyDemand": 1, "onHand": 10, "suggestedReplenishment": 20,
            "demandSource": "ISSUE_OUT stock movements (proxy)"}]}}
}

ENDPOINTS = [
    "/ai/explain-scenario",
    "/ai/summarize-kpis",
    "/ai/demand-insights",
]


class TestAIService(unittest.TestCase):
    def test_health_endpoint(self):
        response = client.get("/health")

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["status"], "ok")

    def test_readiness_endpoint(self):
        response = client.get("/ready")

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["status"], "ready")

    def test_all_ai_endpoints(self):
        for endpoint in ENDPOINTS:
            with self.subTest(endpoint=endpoint):
                with patch.object(
                    claude_client,
                    "generate_text",
                    new_callable=AsyncMock,
                ) as mocked_generate:

                    mocked_generate.return_value = "Test explanation"

                    response = client.post(
                        endpoint,
                        json=VALID_PAYLOADS[endpoint],
                    )

                    self.assertEqual(response.status_code, 200)
                    self.assertEqual(
                        response.json()["explanation"],
                        "Test explanation",
                    )

                    mocked_generate.assert_awaited_once()

    def test_arabic_language_is_passed_to_prompt(self):
        payload = {
            "response_language": "ar",
            "business_data": {"scenarioName": "Price adjustment", "scenarioType": "PRICE_CHANGE",
                "snapshotAt": "2026-12-01T00:00:00Z", "metrics": [{"name": "Net sales",
                    "baselineValue": 100, "proposedValue": 110, "absoluteDelta": 10,
                    "percentageDelta": 10, "unit": "EGP"}]},
        }

        with patch(
            "app.routers.scenario.build_scenario_prompt"
        ) as mocked_builder:

            mocked_builder.return_value = (
                "system prompt",
                "user prompt",
            )

            with patch.object(
                claude_client,
                "generate_text",
                new_callable=AsyncMock,
            ) as mocked_generate:

                mocked_generate.return_value = "شرح تجريبي"

                response = client.post(
                    "/ai/explain-scenario",
                    json=payload,
                )

                self.assertEqual(response.status_code, 200)

                mocked_builder.assert_called_once()
                sent_data, sent_language = mocked_builder.call_args.args
                self.assertEqual(sent_language, "ar")
                self.assertEqual(sent_data["metrics"][0]["baselineValue"], "100")

    def test_default_language_is_english(self):
        payload = {
            "business_data": {
                "metrics": [{"name": "Net sales", "value": 100000, "unit": "EGP"}],
            }
        }

        with patch(
            "app.routers.kpi.build_kpi_prompt"
        ) as mocked_builder:

            mocked_builder.return_value = (
                "system prompt",
                "user prompt",
            )

            with patch.object(
                claude_client,
                "generate_text",
                new_callable=AsyncMock,
            ) as mocked_generate:

                mocked_generate.return_value = "Test summary"

                response = client.post(
                    "/ai/summarize-kpis",
                    json=payload,
                )

                self.assertEqual(response.status_code, 200)

                mocked_builder.assert_called_once()
                sent_data, sent_language = mocked_builder.call_args.args
                self.assertEqual(sent_language, "en")
                self.assertEqual(sent_data["metrics"][0]["value"], "100000")

    def test_legacy_language_location(self):
        payload = {
            "business_data": {
                "response_language": "ar",
                "scenarioName": "Price adjustment", "scenarioType": "PRICE_CHANGE",
                "snapshotAt": "2026-12-01T00:00:00Z", "metrics": [{"name": "Net sales",
                    "baselineValue": 100, "proposedValue": 110, "absoluteDelta": 10,
                    "percentageDelta": 10, "unit": "EGP"}],
            }
        }

        with patch(
            "app.routers.scenario.build_scenario_prompt"
        ) as mocked_builder:

            mocked_builder.return_value = (
                "system prompt",
                "user prompt",
            )

            with patch.object(
                claude_client,
                "generate_text",
                new_callable=AsyncMock,
            ) as mocked_generate:

                mocked_generate.return_value = "شرح تجريبي"

                response = client.post(
                    "/ai/explain-scenario",
                    json=payload,
                )

                self.assertEqual(response.status_code, 200)

                mocked_builder.assert_called_once()
                sent_data, sent_language = mocked_builder.call_args.args
                self.assertEqual(sent_language, "ar")
                self.assertEqual(sent_data["metrics"][0]["baselineValue"], "100")

    def test_empty_business_data_is_rejected(self):
        payload = {
            "business_data": {},
        }

        response = client.post(
            "/ai/explain-scenario",
            json=payload,
        )

        self.assertEqual(response.status_code, 422)
        self.assertIn("error", response.json())

    def test_invalid_language_is_rejected(self):
        payload = {
            "response_language": "fr",
            "business_data": {
                "metrics": [{"name": "Net sales", "value": 100000, "unit": "EGP"}],
            },
        }

        response = client.post(
            "/ai/explain-scenario",
            json=payload,
        )

        self.assertEqual(response.status_code, 422)

    def test_unknown_top_level_field_is_rejected(self):
        payload = {
            "response_language": "en",
            "business_data": {
                "metrics": [{"name": "Net sales", "value": 100000, "unit": "EGP"}],
            },
            "unexpected_field": True,
        }

        response = client.post(
            "/ai/explain-scenario",
            json=payload,
        )

        self.assertEqual(response.status_code, 422)

    def test_oversized_business_data_is_rejected(self):
        payload = {
            "business_data": {
                "large_text": "A" * 110_000,
            }
        }

        response = client.post(
            "/ai/explain-scenario",
            json=payload,
        )

        self.assertEqual(response.status_code, 413)

    def test_request_id_header_exists(self):
        with patch.object(
            claude_client,
            "generate_text",
            new_callable=AsyncMock,
        ) as mocked_generate:

            mocked_generate.return_value = "Test explanation"

            response = client.post(
                "/ai/explain-scenario",
                json=VALID_PAYLOADS["/ai/explain-scenario"],
            )

            self.assertEqual(response.status_code, 200)
            self.assertIn("X-Request-ID", response.headers)

    def test_configuration_error_returns_503(self):
        with patch.object(
            claude_client,
            "generate_text",
            new_callable=AsyncMock,
        ) as mocked_generate:

            mocked_generate.side_effect = ClaudeConfigurationError(
                "Missing configuration"
            )

            response = client.post(
                "/ai/explain-scenario",
                json=VALID_PAYLOADS["/ai/explain-scenario"],
            )

            self.assertEqual(response.status_code, 503)

    def test_provider_error_returns_502(self):
        with patch.object(
            claude_client,
            "generate_text",
            new_callable=AsyncMock,
        ) as mocked_generate:

            mocked_generate.side_effect = ClaudeProviderError(
                "Provider unavailable"
            )

            response = client.post(
                "/ai/explain-scenario",
                json=VALID_PAYLOADS["/ai/explain-scenario"],
            )

            self.assertEqual(response.status_code, 502)

    def test_response_error_returns_502(self):
        with patch.object(
            claude_client,
            "generate_text",
            new_callable=AsyncMock,
        ) as mocked_generate:

            mocked_generate.side_effect = ClaudeResponseError(
                "Empty provider response"
            )

            response = client.post(
                "/ai/explain-scenario",
                json=VALID_PAYLOADS["/ai/explain-scenario"],
            )

            self.assertEqual(response.status_code, 502)


if __name__ == "__main__":
    unittest.main(verbosity=2)
