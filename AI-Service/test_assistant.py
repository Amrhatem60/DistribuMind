from fastapi.testclient import TestClient
from pydantic import SecretStr

from app.config import settings
from app.main import app


def payload():
    return {"business_data": {
        "question": "Summarize this month's invoiced sales",
        "period": {"from": "2026-12-01", "to": "2026-12-07"},
        "metrics": [{"name": "Invoiced sales", "value": 25, "unit": "EGP"}],
        "limitations": ["Issued invoices only"],
    }}


def test_assistant_requires_service_token_and_labels_mock(monkeypatch):
    monkeypatch.setattr(settings, "ai_service_token", SecretStr("assistant-test-token"))
    monkeypatch.setattr(settings, "ai_mock_mode", True)
    with TestClient(app) as client:
        assert client.post("/ai/assistant", json=payload()).status_code == 401
        headers = {"Authorization": "Bearer assistant-test-token"}
        response = client.post("/ai/assistant", json=payload(), headers=headers)
        assert response.status_code == 200
        assert response.json()["simulated"] is True
        assert response.json()["source"] == "simulated"
        invalid = payload()
        invalid["business_data"]["unexpected"] = "rejected"
        assert client.post("/ai/assistant", json=invalid, headers=headers).status_code == 422


def test_assistant_real_mode_does_not_fall_back_without_key(monkeypatch):
    monkeypatch.setattr(settings, "ai_service_token", SecretStr("assistant-test-token"))
    monkeypatch.setattr(settings, "ai_mock_mode", False)
    monkeypatch.setattr(settings, "anthropic_api_key", None)
    with TestClient(app) as client:
        response = client.post("/ai/assistant", json=payload(), headers={"Authorization": "Bearer assistant-test-token"})
        assert response.status_code == 503
        assert "simulated" not in response.json()


def test_assistant_reports_missing_context_without_a_provider_call(monkeypatch):
    monkeypatch.setattr(settings, "ai_service_token", SecretStr("assistant-test-token"))
    monkeypatch.setattr(settings, "ai_mock_mode", False)
    monkeypatch.setattr(settings, "anthropic_api_key", None)
    request = payload()
    request["business_data"]["metrics"] = []
    with TestClient(app) as client:
        response = client.post("/ai/assistant", json=request,
                               headers={"Authorization": "Bearer assistant-test-token"})
        assert response.status_code == 200
        assert response.json()["simulated"] is False
        assert response.json()["source"] == "local"
        assert "no verified metrics" in response.json()["explanation"]
