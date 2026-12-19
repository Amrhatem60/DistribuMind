from datetime import date, timedelta
from typing import Annotated, Literal

from fastapi import APIRouter
from pydantic import BaseModel, ConfigDict, Field, model_validator

from app.services.forecasting import forecast

router = APIRouter()
Quantity = Annotated[float, Field(ge=0, le=1e15, allow_inf_nan=False)]


class Observation(BaseModel):
    model_config = ConfigDict(extra="forbid")
    date: date
    quantity: Quantity | None


class ForecastRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")
    observations: list[Observation] = Field(min_length=1, max_length=730)
    frequency: Literal["DAILY", "WEEKLY"]
    horizon: Literal[7, 30, 90]
    available: Quantity | None = None
    stockoutDays: int = Field(default=0, ge=0, le=730)
    stockoutEvidenceComplete: bool = False
    leadTimeDays: int | None = Field(default=None, ge=1, le=90)
    serviceLevel: float | None = Field(default=None, ge=50, le=99, allow_inf_nan=False)

    @model_validator(mode="after")
    def chronological(self):
        if self.observations[-1].date.year > 2200 or self.observations[0].date.year < 1900:
            raise ValueError("History dates are outside the supported range.")
        if any(b.date - a.date != timedelta(days=1) for a, b in zip(self.observations, self.observations[1:])):
            raise ValueError("Send consecutive dates in order, using null for unobserved dates.")
        return self


@router.post("/forecast")
def demand_forecast(request: ForecastRequest):
    return forecast(request)

