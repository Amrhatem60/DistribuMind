import hmac

from fastapi import HTTPException, Request, status

from app.config import configured_value, settings


def require_internal_service_token(request: Request) -> None:
    configured = settings.ai_service_token
    if not configured_value(configured):
        if settings.ai_mock_mode and settings.environment.strip().lower() in {"development", "test"}:
            return
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Internal AI service authentication is not configured.",
        )

    authorization = request.headers.get("Authorization", "")
    scheme, _, supplied = authorization.partition(" ")
    expected = configured.get_secret_value()
    if scheme.lower() != "bearer" or not supplied or not hmac.compare_digest(supplied, expected):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Internal service authentication failed.",
            headers={"WWW-Authenticate": "Bearer"},
        )
