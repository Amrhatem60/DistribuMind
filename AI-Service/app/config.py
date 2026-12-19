from pathlib import Path
from pydantic import Field, SecretStr
from pydantic_settings import BaseSettings, SettingsConfigDict


BASE_DIR = Path(__file__).resolve().parent.parent
ENV_FILE = BASE_DIR / ".env"

def configured_value(value: str | SecretStr | None) -> bool:
    if isinstance(value, SecretStr):
        value = value.get_secret_value()
    normalized = value.strip().lower() if value else ""
    return bool(normalized) and not any(marker in normalized for marker in (
        "replace-with", "placeholder", "your_authorized_api_key", "your_account_model_id",
    ))


class Settings(BaseSettings):
    
    app_name: str = "DistribuMind AI Service"
    app_version: str = "1.0.0"
    environment: str = "development"
    debug: bool = False

    ai_service_token: SecretStr | None = None

    # Anthropic Configuration
    anthropic_api_key: SecretStr | None = None
    anthropic_model: str = ""

    # AI Service Configuration
    ai_mock_mode: bool = True

    ai_request_timeout_seconds: int = Field(
        default=30,
        gt=0,
        le=300,
    )

    ai_max_output_tokens: int = Field(
        default=1200,
        gt=0,
        le=8192,
    )

    ai_max_response_chars: int = Field(
        default=12000,
        gt=0,
        le=50000,
    )

    model_config = SettingsConfigDict(
        env_file=str(ENV_FILE),
        env_file_encoding="utf-8",
        case_sensitive=False,
        extra="ignore",
        env_ignore_empty=True,
    )


settings = Settings()

