from fastapi import APIRouter, HTTPException, status
from app.schemas.requests import DemandInsightsRequest
from app.schemas.responses import DemandInsightsResponse

from app.services.claude_client import (
    ClaudeConfigurationError,
    ClaudeProviderError,
    ClaudeResponseError,
    claude_client,
)

from app.services.prompts import build_demand_prompt


router = APIRouter()


@router.post(
    "/demand-insights",
    response_model=DemandInsightsResponse,
    summary="Generate demand planning insights",
    description=(
        "Explains the supplied demand plan, "
        "demand estimation method and replenishment suggestions. "
        "The AI service does not calculate demand."
    ),
)
async def get_demand_insights(
    request: DemandInsightsRequest,
) -> DemandInsightsResponse:

    system_prompt, user_prompt = build_demand_prompt(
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
            detail="The AI provider could not generate demand insights.",
        ) from exc

    return DemandInsightsResponse(
        explanation=explanation,
    )

