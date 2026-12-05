import json
import re
from typing import Any, Literal

from pydantic import (
    BaseModel,
    ConfigDict,
    Field,
    field_validator,
    model_validator,
)


ResponseLanguage = Literal["en", "ar"]

MAX_BUSINESS_DATA_BYTES = 100_000

SENSITIVE_FIELD_NAMES = {
    "customerid",
    "customername",
    "customeremail",
    "customerphone",
    "customeraddress",
    "contactname",
    "contactemail",
    "contactphone",
    "contactaddress",
    "firstname",
    "lastname",
    "fullname",
    "email",
    "phone",
    "phonenumber",
    "mobile",
    "mobilenumber",
    "address",
    "streetaddress",
    "personaladdress",
    "dateofbirth",
    "nationalid",
    "passportnumber",
    "bankaccountnumber",
}


def find_sensitive_field(
    value: Any,
    path: str = "business_data",
) -> str | None:
    """
    Find obvious personal-data field names recursively.

    This is a defensive key-name check, not a complete
    personal-data detection system.
    """

    if isinstance(value, dict):
        for key, child in value.items():
            normalized_key = re.sub(
                r"[^a-z0-9]",
                "",
                str(key).lower(),
            )

            current_path = f"{path}.{key}"

            if normalized_key in SENSITIVE_FIELD_NAMES:
                return current_path

            nested_result = find_sensitive_field(
                child,
                current_path,
            )

            if nested_result:
                return nested_result

    elif isinstance(value, list):
        for index, item in enumerate(value):
            nested_result = find_sensitive_field(
                item,
                f"{path}[{index}]",
            )

            if nested_result:
                return nested_result

    return None


class AIBaseRequest(BaseModel):

    model_config = ConfigDict(
        extra="forbid",
        str_strip_whitespace=True,
    )

    response_language: ResponseLanguage = Field(
        default="en",
        description="Explanation language: en or ar.",
    )

    business_data: dict[str, Any] = Field(
        ...,
        min_length=1,
        description=(
            "Aggregated business data prepared by Spring Boot. "
            "Must not contain customer personal information."
        ),
    )

    @model_validator(mode="before")
    @classmethod
    def support_legacy_language_location(cls, values):

        if not isinstance(values, dict):
            return values

        values = dict(values)

        business_data = values.get("business_data")

        if isinstance(business_data, dict):
            business_data = dict(business_data)

            legacy_language = business_data.pop(
                "response_language",
                None,
            )

            if "response_language" not in values:
                if legacy_language is not None:
                    values["response_language"] = legacy_language

            values["business_data"] = business_data

        return values

    @field_validator("business_data")
    @classmethod
    def validate_business_data(cls, value):

        if not value:
            raise ValueError(
                "business_data must not be empty."
            )

        sensitive_path = find_sensitive_field(value)

        if sensitive_path:
            raise ValueError(
                "Potential personal data field is not allowed: "
                f"{sensitive_path}"
            )

        try:
            serialized = json.dumps(
                value,
                ensure_ascii=False,
                allow_nan=False,
            )

        except (TypeError, ValueError) as exc:
            raise ValueError(
                "business_data must contain valid JSON-compatible values."
            ) from exc

        payload_size = len(
            serialized.encode("utf-8")
        )

        if payload_size > MAX_BUSINESS_DATA_BYTES:
            raise ValueError(
                "business_data exceeds the maximum allowed size of 100 KB."
            )

        return value


class ScenarioExplanationRequest(AIBaseRequest):
    pass


class KPISummaryRequest(AIBaseRequest):
    pass


class DemandInsightsRequest(AIBaseRequest):
    pass
