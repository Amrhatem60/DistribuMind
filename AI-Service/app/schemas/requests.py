import json
from datetime import date, datetime
from decimal import Decimal
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, field_validator, model_validator

ResponseLanguage = Literal["en", "ar"]
MAX_BUSINESS_DATA_BYTES = 100_000


class StrictBusinessModel(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True, populate_by_name=True)


class MetricValue(StrictBusinessModel):
    name: str = Field(min_length=1, max_length=100)
    value: Decimal | None
    unit: str | None = Field(default=None, max_length=40)

    @field_validator("value")
    @classmethod
    def finite_value(cls, value):
        if value is not None and not value.is_finite():
            raise ValueError("Metric values must be finite.")
        return value


class ScenarioMetric(StrictBusinessModel):
    name: str = Field(min_length=1, max_length=100)
    baseline_value: Decimal | None = Field(alias="baselineValue")
    proposed_value: Decimal | None = Field(alias="proposedValue")
    absolute_delta: Decimal | None = Field(alias="absoluteDelta")
    percentage_delta: Decimal | None = Field(alias="percentageDelta")
    unit: str | None = Field(default=None, max_length=40)


class ScenarioBusinessData(StrictBusinessModel):
    scenario_name: str = Field(alias="scenarioName", min_length=1, max_length=180)
    scenario_type: str = Field(alias="scenarioType", min_length=1, max_length=100)
    snapshot_at: datetime = Field(alias="snapshotAt")
    metrics: list[ScenarioMetric] = Field(min_length=1, max_length=100)
    assumptions: list[str] = Field(default_factory=list, max_length=100)
    limitations: list[str] = Field(default_factory=list, max_length=100)


class Period(StrictBusinessModel):
    from_date: date = Field(alias="from")
    to_date: date = Field(alias="to")

    @model_validator(mode="after")
    def valid_range(self):
        if self.to_date < self.from_date:
            raise ValueError("The reporting period is invalid.")
        return self


class KPIMetric(StrictBusinessModel):
    name: str = Field(min_length=1, max_length=100)
    value: Decimal | None
    unit: str | None = Field(default=None, max_length=40)
    comparison: Decimal | None = None

    @field_validator("value", "comparison")
    @classmethod
    def finite_values(cls, value):
        if value is not None and not value.is_finite():
            raise ValueError("Metric values must be finite.")
        return value


class KPIBusinessData(StrictBusinessModel):
    period: Period | None = None
    metrics: list[KPIMetric] = Field(min_length=1, max_length=200)
    limitations: list[str] = Field(default_factory=list, max_length=100)


class DemandRow(StrictBusinessModel):
    product_name: str = Field(alias="productName", min_length=1, max_length=150)
    warehouse_name: str = Field(alias="warehouseName", min_length=1, max_length=120)
    total_demand: Decimal = Field(alias="totalDemand", ge=0)
    average_daily_demand: Decimal = Field(alias="averageDailyDemand", ge=0)
    on_hand: Decimal = Field(alias="onHand", ge=0)
    suggested_replenishment: Decimal = Field(alias="suggestedReplenishment", ge=0)
    demand_source: str = Field(alias="demandSource", min_length=1, max_length=160)
    actual_invoiced_units: Decimal | None = Field(default=None, alias="actualInvoicedUnits", ge=0)

    @field_validator("total_demand", "average_daily_demand", "on_hand", "suggested_replenishment", "actual_invoiced_units")
    @classmethod
    def finite_quantities(cls, value):
        if value is not None and not value.is_finite():
            raise ValueError("Demand quantities must be finite.")
        return value


class DemandBusinessData(StrictBusinessModel):
    from_date: date = Field(alias="from")
    to_date: date = Field(alias="to")
    coverage_days: int = Field(alias="coverageDays", ge=1, le=365)
    rows: list[DemandRow] = Field(max_length=1000)

    @model_validator(mode="after")
    def valid_range(self):
        if self.to_date < self.from_date:
            raise ValueError("The demand period is invalid.")
        return self


class AIBaseRequest(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True, populate_by_name=True)

    response_language: ResponseLanguage = Field(default="en")

    @model_validator(mode="before")
    @classmethod
    def support_legacy_language_location(cls, values):
        if not isinstance(values, dict):
            return values
        values = dict(values)
        business_data = values.get("business_data")
        if isinstance(business_data, dict):
            business_data = dict(business_data)
            legacy_language = business_data.pop("response_language", None)
            if "response_language" not in values and legacy_language is not None:
                values["response_language"] = legacy_language
            values["business_data"] = business_data
        return values

    @model_validator(mode="after")
    def enforce_payload_size(self):
        data = self.business_data.model_dump(mode="json", by_alias=True)
        serialized = json.dumps(data, ensure_ascii=False, allow_nan=False)
        if len(serialized.encode("utf-8")) > MAX_BUSINESS_DATA_BYTES:
            raise ValueError("business_data exceeds the maximum allowed size of 100 KB.")
        return self


class ScenarioExplanationRequest(AIBaseRequest):
    business_data: ScenarioBusinessData


class KPISummaryRequest(AIBaseRequest):
    business_data: KPIBusinessData


class DemandInsightsRequest(AIBaseRequest):
    business_data: DemandBusinessData
