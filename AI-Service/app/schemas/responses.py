from typing import Literal
from pydantic import BaseModel, ConfigDict, Field
from app.config import settings

class AIBaseResponse(BaseModel):
    """
    Common response contract returned by DistribuMind AI Service.
    """

    model_config = ConfigDict(
        extra="forbid",
        str_strip_whitespace=True,
    )

    explanation: str = Field(
        ...,
        min_length=1,
        max_length=settings.ai_max_response_chars,
        description=(
            "AI-generated business explanation. "
            "Must be displayed as an AI-generated explanation."
        ),
    )
    source: Literal["simulated", "claude", "local"] = Field(
        default_factory=lambda: "simulated" if settings.ai_mock_mode else "claude"
    )

class ScenarioExplanationResponse(AIBaseResponse):
    pass


class KPISummaryResponse(AIBaseResponse):
    pass


class DemandInsightsResponse(AIBaseResponse):
    pass
