from fastapi import APIRouter, HTTPException, status
from app.schemas.requests import ScenarioExplanationRequest
from app.schemas.responses import ScenarioExplanationResponse
from app.services.claude_client import (
    ClaudeConfigurationError,
    ClaudeProviderError,
    ClaudeResponseError,
    claude_client,
)
from app.services.prompts import build_scenario_prompt


router = APIRouter()


@router.post(
    "/explain-scenario",
    response_model=ScenarioExplanationResponse,
    summary="Explain a business scenario",
    description=(
        "Explains baseline and proposed scenario results, "
        "including supplied deltas, assumptions and limitations. "
        "The AI service does not calculate or approve scenarios."
    ),
)
async def explain_scenario(
    request: ScenarioExplanationRequest,
) -> ScenarioExplanationResponse:

    system_prompt, user_prompt = build_scenario_prompt(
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
            detail="The AI provider could not explain the scenario.",
        ) from exc

    return ScenarioExplanationResponse(
        explanation=explanation,
    )

