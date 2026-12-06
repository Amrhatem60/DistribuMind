from fastapi import APIRouter, HTTPException, status

from app.schemas.requests import KPISummaryRequest
from app.schemas.responses import KPISummaryResponse

from app.services.claude_client import (
    ClaudeConfigurationError,
    ClaudeProviderError,
    ClaudeResponseError,
    claude_client,
)

from app.services.prompts import build_kpi_prompt


router = APIRouter()


@router.post(
    "/summarize-kpis",
    response_model=KPISummaryResponse,
    summary="Summarize business KPIs",
    description=(
        "Generates a natural-language summary of "
        "the supplied dashboard KPIs and comparisons. "
        "The AI service does not calculate KPI values."
    ),
)
async def summarize_kpis(
    request: KPISummaryRequest,
) -> KPISummaryResponse:

    system_prompt, user_prompt = build_kpi_prompt(
        request.business_data.model_dump(mode="json", by_alias=True),
        request.response_language,
    )

    try:
        explanation = await claude_client.generate_text(
            system_prompt=system_prompt,
            user_prompt=user_prompt,
        )

    except ClaudeConfigurationError as exc:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="AI service is not configured correctly.",
        ) from exc

    except (ClaudeProviderError, ClaudeResponseError) as exc:
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail="The AI provider could not summarize the KPIs.",
        ) from exc

    return KPISummaryResponse(
        explanation=explanation,
    )

