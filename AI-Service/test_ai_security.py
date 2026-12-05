import unittest
from pydantic import ValidationError
from app.schemas.requests import (
    ScenarioExplanationRequest,
    KPISummaryRequest,
    DemandInsightsRequest,
)

from app.schemas.responses import (
    ScenarioExplanationResponse,
)

from app.services.prompts import (
    build_scenario_prompt,
    build_kpi_prompt,
    build_demand_prompt,
)


class TestAISecurityAndContracts(unittest.TestCase):
    def test_personal_data_field_is_rejected(self):
        with self.assertRaises(ValidationError):
            ScenarioExplanationRequest(
                business_data={
                    "metrics": {
                        "revenue": 100000,
                    },
                    "customerEmail": "private@example.com",
                }
            )


    def test_nested_personal_data_field_is_rejected(self):
        with self.assertRaises(ValidationError):
            DemandInsightsRequest(
                business_data={
                    "rows": [
                        {
                            "productName": "Product A",
                            "customerPhone": "123456789",
                        }
                    ]
                }
            )



    def test_personal_data_value_is_not_returned_in_error(self):
        from fastapi.testclient import TestClient
        from app.main import app

        secret_value = "private@example.com"
        client = TestClient(app)
        response = client.post(
            "/ai/explain-scenario",
            json={
                "response_language": "en",
                "business_data": {
                    "customerEmail": secret_value
                }
            },
        )

        self.assertEqual(response.status_code, 422)
        self.assertNotIn(secret_value, response.text)
        self.assertIn("VALIDATION_ERROR", response.text)


    def test_oversized_payload_is_rejected(self):
        with self.assertRaises(ValidationError):
            ScenarioExplanationRequest(
                business_data={
                    "large_text": "A" * 110_000,
                }
            )


    def test_empty_business_data_is_rejected(self):
        with self.assertRaises(ValidationError):
            KPISummaryRequest(
                business_data={}
            )


    def test_invalid_language_is_rejected(self):
        with self.assertRaises(ValidationError):
            ScenarioExplanationRequest(
                response_language="fr",
                business_data={
                    "revenue": 100000,
                },
            )


    def test_response_must_not_be_empty(self):
        with self.assertRaises(ValidationError):
            ScenarioExplanationResponse(
                explanation="   "
            )


    def test_response_maximum_length_is_enforced(self):
        from app.config import settings
        
        with self.assertRaises(ValidationError):
            ScenarioExplanationResponse(
                explanation="A" * (
                    settings.ai_max_response_chars + 1
                )
            )


    def test_scenario_prompt_supports_arabic(self):
        system_prompt, user_prompt = build_scenario_prompt(
            {
                "baseline": {
                    "revenue": 100000,
                },
                "proposed": {
                    "revenue": 120000,
                },
            },
            "ar",
        )

        self.assertIn(
            "Requested response language: ar",
            user_prompt,
        )

        self.assertIn(
            "SCENARIO EXPLANATION",
            system_prompt,
        )


    def test_kpi_prompt_supports_english(self):
        system_prompt, user_prompt = build_kpi_prompt(
            {
                "revenue": 100000,
            },
            "en",
        )

        self.assertIn(
            "Requested response language: en",
            user_prompt,
        )

        self.assertIn(
            "KPI DASHBOARD SUMMARY",
            system_prompt,
        )


    def test_demand_prompt_mentions_issue_out_limitation(self):
        system_prompt, user_prompt = build_demand_prompt(
            {
                "demandSource": (
                    "ISSUE_OUT stock movements "
                    "(proxy for fulfilled demand; sales integration pending)"
                )
            },
            "en",
        )

        self.assertIn(
            "ISSUE_OUT",
            system_prompt,
        )

        self.assertIn(
            "sales integration pending",
            user_prompt,
        )


if __name__ == "__main__":
    unittest.main(verbosity=2)
