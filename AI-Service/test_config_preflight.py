import tempfile
import unittest
from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path

import preflight_ai_config


class TestAiConfigPreflight(unittest.TestCase):
    def run_preflight(self, content):
        with tempfile.TemporaryDirectory() as directory:
            env_file = Path(directory) / ".env"
            env_file.write_text(content, encoding="utf-8")
            requirements_file = Path(directory) / "requirements.txt"
            requirements_file.write_text(
                "fastapi>=0.115\npydantic>=2.7\n",
                encoding="utf-8",
            )
            output = StringIO()
            with redirect_stdout(output):
                status = preflight_ai_config.run_preflight(env_file, requirements_file)
            return status, output.getvalue()

    def test_mock_mode_passes_without_provider_credentials(self):
        status, output = self.run_preflight(
            "AI_MOCK_MODE=true\nENVIRONMENT=development\n"
        )
        self.assertEqual(status, 0)
        self.assertIn("AI mode: mock", output)
        self.assertNotIn("ANTHROPIC_API_KEY is missing", output)

    def test_real_mode_reports_missing_credentials_without_values(self):
        secret_marker = "must-not-be-displayed"
        status, output = self.run_preflight(
            "AI_MOCK_MODE=false\nENVIRONMENT=development\n"
            f"ANTHROPIC_API_KEY=\nANTHROPIC_MODEL=\nAI_SERVICE_TOKEN={secret_marker}\n"
        )
        self.assertEqual(status, 1)
        self.assertIn("ANTHROPIC_API_KEY is missing", output)
        self.assertIn("ANTHROPIC_MODEL is missing", output)
        self.assertNotIn(secret_marker, output)

    def test_real_mode_requires_internal_service_token(self):
        status, output = self.run_preflight(
            "AI_MOCK_MODE=false\nENVIRONMENT=development\n"
            "ANTHROPIC_API_KEY=sk-placeholder\nANTHROPIC_MODEL=claude-placeholder\n"
            "AI_SERVICE_TOKEN=\n"
        )
        self.assertEqual(status, 1)
        self.assertIn("AI_SERVICE_TOKEN is missing", output)
        self.assertNotIn("sk-placeholder", output)
        self.assertNotIn("claude-placeholder", output)


if __name__ == "__main__":
    unittest.main(verbosity=2)
