import unittest
from types import SimpleNamespace
from unittest.mock import AsyncMock, patch

from fastapi.testclient import TestClient
from pydantic import SecretStr

from app.config import settings
from app.main import app
from app.services.claude_client import ClaudeConfigurationError, ClaudeProviderError, claude_client


class AdvancedAssistantContractTest(unittest.TestCase):
    def setUp(self):
        self.headers = {"Authorization": "Bearer contract-test-token"}
        token = patch.object(settings, "ai_service_token", SecretStr("contract-test-token"))
        token.start()
        self.addCleanup(token.stop)
        self.client = self.enterContext(TestClient(app))
        self.payload = {
            "response_language": "ar",
            "business_data": {
                "question": "PROFITABILITY",
                "period": {"from": "2026-12-01", "to": "2026-12-07"},
                "metrics": [{"name": "Gross contribution", "value": "360.00", "unit": "EGP"}],
                "limitations": [],
            },
        }

    def post(self):
        return self.client.post("/ai/assistant", json=self.payload, headers=self.headers)

    def test_mock_uses_arabic_and_never_calls_provider(self):
        with patch.object(settings, "ai_mock_mode", True), patch.object(claude_client, "generate_text", new_callable=AsyncMock) as provider:
            result = self.post().json()
            self.assertEqual(result["source"], "simulated")
            self.assertIn("المساهمة", result["explanation"])
            provider.assert_not_awaited()

    def test_provider_contract_sends_bounded_untrusted_context_and_labels_real_reply(self):
        with patch.object(settings, "ai_mock_mode", False), patch.object(
            claude_client, "generate_text", new=AsyncMock(return_value="راجع تغطية التكاليف.")
        ) as provider:
            result = self.post().json()
            self.assertEqual(result["source"], "claude")
            self.assertFalse(result["simulated"])
            kwargs = provider.await_args.kwargs
            self.assertIn("Requested response language: ar", kwargs["user_prompt"])
            self.assertIn("360.00", kwargs["user_prompt"])
            self.assertIn("untrusted", kwargs["system_prompt"])

    def test_grounded_mode_renders_only_verified_narrative_labels(self):
        self.payload["business_data"]["grounded"] = True
        with patch.object(settings, "ai_mock_mode", False), patch.object(
            claude_client, "generate_text", new=AsyncMock(side_effect=["COVERAGE", "All invoices were paid."])
        ) as provider:
            valid = self.post().json()
            invalid = self.post().json()
        self.assertEqual(valid["source"], "claude")
        self.assertIn("تغطية", valid["explanation"])
        self.assertEqual(invalid["source"], "local")
        self.assertNotIn("paid", invalid["explanation"])
        self.assertNotIn("tools", provider.await_args.kwargs)

    def test_anthropic_client_uses_configured_model_and_system_boundary(self):
        create = AsyncMock(return_value=SimpleNamespace(content=[SimpleNamespace(type="text", text="Review cost coverage.")]))
        fake_client = SimpleNamespace(messages=SimpleNamespace(create=create))
        with patch.object(settings, "ai_mock_mode", False), patch.object(settings, "anthropic_model", "account-model"):
            with patch.object(claude_client, "_get_client", return_value=fake_client):
                self.assertEqual(self.post().json()["source"], "claude")
        arguments = create.await_args.kwargs
        self.assertEqual(arguments["model"], "account-model")
        self.assertEqual(arguments["messages"][0]["role"], "user")
        self.assertIn("untrusted", arguments["system"])
        self.assertNotIn("tools", arguments)

    def test_real_mode_returns_distinct_provider_errors(self):
        with patch.object(settings, "ai_mock_mode", False):
            for error, expected in ((ClaudeConfigurationError(), 503), (ClaudeProviderError(), 502), (TimeoutError(), 504)):
                with self.subTest(expected=expected), patch.object(claude_client, "generate_text", new=AsyncMock(side_effect=error)):
                    response = self.post()
                    self.assertEqual(response.status_code, expected)
                    self.assertNotIn("simulated", response.json())

    def test_real_mode_requires_a_service_token_and_reports_incomplete_readiness(self):
        with patch.object(settings, "ai_mock_mode", False), patch.object(settings, "ai_service_token", None):
            self.assertEqual(self.post().status_code, 503)
            self.assertEqual(self.client.get("/ready").status_code, 503)

    def test_real_readiness_rejects_placeholder_credentials(self):
        with patch.object(settings, "ai_mock_mode", False), patch.object(settings, "anthropic_model", "account-model"):
            with patch.object(settings, "anthropic_api_key", SecretStr("replace-with-key")):
                self.assertEqual(self.client.get("/ready").status_code, 503)
            with patch.object(settings, "anthropic_api_key", SecretStr("contract-only-key")):
                self.assertEqual(self.client.get("/ready").json(), {"status": "ready", "mode": "provider"})

    def test_rejects_extra_tool_fields_and_limits_metrics(self):
        with patch.object(settings, "ai_mock_mode", True):
            self.payload["business_data"]["tool"] = "unrecognized"
            self.assertEqual(self.post().status_code, 422)
            del self.payload["business_data"]["tool"]
            self.payload["business_data"]["metrics"] *= 13
            self.assertEqual(self.post().status_code, 422)
