import unittest
from unittest.mock import AsyncMock, patch
from fastapi.testclient import TestClient
from app.main import app
from app.services.claude_client import claude_client

class TestAIContracts(unittest.TestCase):
    def setUp(self):
        self.client = TestClient(app)


    def test_all_endpoints_accept_valid_requests(self):
        endpoints = [
            "/ai/explain-scenario",
            "/ai/summarize-kpis",
            "/ai/demand-insights",
        ]

        payload = {
            "response_language": "en",
            "business_data": {
                "reporting_period": "2026-12",
                "metrics": [
                    {
                        "name": "Net Sales",
                        "value": 100000,
                        "unit": "EGP",
                    }
                ],
            },
        }

        for endpoint in endpoints:
            with patch.object(
                claude_client,
                "generate_text",
                new_callable=AsyncMock,
            ) as mocked_generate:

                mocked_generate.return_value = "Test explanation"

                response = self.client.post(
                    endpoint,
                    json=payload,
                )

                self.assertEqual(response.status_code, 200)
                self.assertEqual(
                    response.json(),
                    {"explanation": "Test explanation"},
                )

                mocked_generate.assert_awaited_once()


    def test_arabic_response_language(self):
        with patch.object(
            claude_client,
            "generate_text",
            new_callable=AsyncMock,
        ) as mocked_generate:

            mocked_generate.return_value = "شرح تجريبي"

            response = self.client.post(
                "/ai/summarize-kpis",
                json={
                    "response_language": "ar",
                    "business_data": {"revenue": 100000},
                },
            )

            self.assertEqual(response.status_code, 200)

            user_prompt = mocked_generate.await_args.kwargs[
                "user_prompt"
            ]

            self.assertIn(
                "Requested response language: ar",
                user_prompt,
            )


    def test_default_language_is_english(self):
        with patch.object(
            claude_client,
            "generate_text",
            new_callable=AsyncMock,
        ) as mocked_generate:

            mocked_generate.return_value = "Test explanation"

            response = self.client.post(
                "/ai/summarize-kpis",
                json={
                    "business_data": {"revenue": 100000},
                },
            )

            self.assertEqual(response.status_code, 200)

            user_prompt = mocked_generate.await_args.kwargs[
                "user_prompt"
            ]

            self.assertIn(
                "Requested response language: en",
                user_prompt,
            )


    def test_legacy_language_location(self):
        with patch.object(
            claude_client,
            "generate_text",
            new_callable=AsyncMock,
        ) as mocked_generate:

            mocked_generate.return_value = "شرح تجريبي"

            response = self.client.post(
                "/ai/summarize-kpis",
                json={
                    "business_data": {
                        "response_language": "ar",
                        "revenue": 100000,
                    },
                },
            )

            self.assertEqual(response.status_code, 200)

            user_prompt = mocked_generate.await_args.kwargs[
                "user_prompt"
            ]

            self.assertIn(
                "Requested response language: ar",
                user_prompt,
            )

            self.assertNotIn(
                '"response_language": "ar"',
                user_prompt,
            )


    def test_empty_business_data_is_rejected(self):
        response = self.client.post(
            "/ai/summarize-kpis",
            json={"business_data": {}},
        )

        self.assertEqual(response.status_code, 422)


    def test_invalid_language_is_rejected(self):
        response = self.client.post(
            "/ai/summarize-kpis",
            json={
                "response_language": "fr",
                "business_data": {"revenue": 100000},
            },
        )

        self.assertEqual(response.status_code, 422)

    def test_unknown_top_level_field_is_rejected(self):
        response = self.client.post(
            "/ai/summarize-kpis",
            json={
                "response_language": "en",
                "business_data": {"revenue": 100000},
                "unknown_field": "unexpected",
            },
        )

        self.assertEqual(response.status_code, 422)


if __name__ == "__main__":
    unittest.main(verbosity=2)
