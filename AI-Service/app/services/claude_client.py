import json
from typing import Any

from anthropic import AsyncAnthropic, AnthropicError

from app.config import settings


class ClaudeConfigurationError(RuntimeError):
    """Raised when Claude configuration is missing or invalid."""


class ClaudeProviderError(RuntimeError):
    """Raised when the Anthropic provider request fails."""


class ClaudeResponseError(RuntimeError):
    """Raised when a response cannot be generated or is unusable."""


def _extract_business_data(user_prompt: str) -> tuple[str, dict[str, Any]]:
    """
    Extract the feature name and business JSON from the prompt
    created by app.services.prompts.
    """

    feature_name = "Business Explanation"

    for line in user_prompt.splitlines():
        if line.startswith("Feature:"):
            feature_name = line.split(":", 1)[1].strip()
            break

    start_tag = "<business_data>"
    end_tag = "</business_data>"

    start = user_prompt.find(start_tag)
    end = user_prompt.find(end_tag)

    if start == -1 or end == -1 or end <= start:
        raise ClaudeResponseError(
            "Mock Mode could not locate business_data in the prompt."
        )

    json_text = user_prompt[
        start + len(start_tag):end
    ].strip()

    try:
        business_data = json.loads(json_text)
    except json.JSONDecodeError as exc:
        raise ClaudeResponseError(
            "Mock Mode received invalid business JSON."
        ) from exc

    if not isinstance(business_data, dict) or not business_data:
        raise ClaudeResponseError(
            "Mock Mode requires a non-empty business_data object."
        )

    return feature_name, business_data


def _format_value(value: Any) -> str:
    """Format supplied values without calculating or changing them."""

    if value is None:
        return "Undefined / غير محدد"

    if isinstance(value, bool):
        return "Yes" if value else "No"

    if isinstance(value, dict):
        parts = []

        for key, nested_value in list(value.items())[:8]:
            parts.append(
                f"{_humanize_key(str(key))}: {_format_value(nested_value)}"
            )

        return "; ".join(parts)

    if isinstance(value, list):
        if not value:
            return "No items"

        if all(not isinstance(item, (dict, list)) for item in value):
            return ", ".join(str(item) for item in value[:8])

        return f"{len(value)} records"

    return str(value)


def _humanize_key(key: str, language: str = "en") -> str:
    """Convert JSON field names into readable labels."""

    labels = {
        "baseline": "Baseline",
        "scenario": "Proposed Scenario",
        "proposed": "Proposed Results",
        "results": "Results",
        "metrics": "Metrics",
        "assumptions": "Assumptions",
        "limitations": "Limitations",
        "revenue": "Revenue",
        "sales": "Sales",
        "netSales": "Net Sales",
        "grossProfit": "Gross Profit",
        "grossMargin": "Gross Margin",
        "grossMarginPercentage": "Gross Margin %",
        "inventoryValue": "Inventory Value",
        "onHand": "On-hand Stock",
        "totalDemand": "Total Demand",
        "averageDailyDemand": "Average Daily Demand",
        "suggestedReplenishment": "Suggested Replenishment",
        "coverageDays": "Coverage Days",
        "demandSource": "Demand Source",
        "productName": "Product",
        "warehouseName": "Warehouse",
        "from": "Period Start",
        "to": "Period End",
        "absoluteDelta": "Absolute Change",
        "percentageDelta": "Percentage Change",
        "delta": "Change",
        "value": "Value",
        "unit": "Unit",
        "status": "Status",
    }

    if key in labels:
        return labels[key]

    # Convert camelCase and snake_case into readable words.
    readable = key.replace("_", " ")

    result = []
    for char in readable:
        if char.isupper() and result:
            result.append(" ")
        result.append(char)

    return "".join(result).strip().capitalize()


def _render_section(
    title: str,
    data: Any,
    language: str,
    max_items: int = 10,
) -> list[str]:
    """Render a data section using only supplied information."""

    lines = [f"\n{title}:"]

    if isinstance(data, dict):
        if not data:
            lines.append("- No data supplied.")
            return lines

        for key, value in list(data.items())[:max_items]:
            label = _humanize_key(str(key), language)
            lines.append(f"- {label}: {_format_value(value)}")

    elif isinstance(data, list):
        if not data:
            lines.append("- No records supplied.")
            return lines

        for index, item in enumerate(data[:max_items], start=1):
            if isinstance(item, dict):
                lines.append(f"- Record {index}:")
                for key, value in list(item.items())[:8]:
                    label = _humanize_key(str(key), language)
                    lines.append(f"  - {label}: {_format_value(value)}")
            else:
                lines.append(f"- {_format_value(item)}")

        if len(data) > max_items:
            lines.append(
                f"- {len(data) - max_items} additional records omitted."
            )

    else:
        lines.append(f"- {_format_value(data)}")

    return lines


def _build_mock_explanation(
    feature_name: str,
    business_data: dict[str, Any],
    language: str,
) -> str:
    """
    Build a data-driven development explanation.

    This is deterministic rule-based output, not an LLM response.
    It never calculates missing business metrics.
    """

    normalized_feature = feature_name.lower()
    lines: list[str] = []

    if language == "ar":
        lines.append("شرح تجريبي للبيانات المقدمة:")
        lines.append(
            "تم إعداد هذا الشرح في Mock Mode اعتمادًا على البيانات "
            "الموجودة في الطلب فقط."
        )
    else:
        lines.append("Business Data Explanation (Mock Mode)")
        lines.append(
            "This explanation is generated from the supplied data only. "
            "No missing business values have been calculated."
        )

    # Scenario Explanation
    if "scenario" in normalized_feature:
        if language == "ar":
            lines.append("\nملخص السيناريو:")
        else:
            lines.append("\nScenario Overview:")

        baseline = business_data.get("baseline")
        if baseline is None:
            baseline = business_data.get("baselineResults")

        proposed = business_data.get("scenario")
        if proposed is None:
            proposed = business_data.get("proposed")
        if proposed is None:
            proposed = business_data.get("scenarioResults")

        if baseline is not None:
            lines.extend(
                _render_section(
                    "الوضع الأساسي" if language == "ar" else "Baseline",
                    baseline,
                    language,
                )
            )

        if proposed is not None:
            lines.extend(
                _render_section(
                    "نتائج السيناريو المقترح"
                    if language == "ar"
                    else "Proposed Scenario",
                    proposed,
                    language,
                )
            )

        # Show supplied deltas only; never calculate them.
        for key in ("deltas", "changes", "comparison"):
            if key in business_data:
                lines.extend(
                    _render_section(
                        "التغييرات المقدمة" if language == "ar"
                        else "Provided Changes",
                        business_data[key],
                        language,
                    )
                )
                break

        for key in ("assumptions", "limitations", "risks"):
            if key in business_data:
                lines.extend(
                    _render_section(
                        _humanize_key(key),
                        business_data[key],
                        language,
                    )
                )

    # KPI Summary
    elif "kpi" in normalized_feature:
        if language == "ar":
            lines.append("\nملخص مؤشرات الأداء:")
        else:
            lines.append("\nKPI Overview:")

        for key in ("metrics", "kpis", "indicators", "results"):
            if key in business_data:
                lines.extend(
                    _render_section(
                        _humanize_key(key),
                        business_data[key],
                        language,
                    )
                )

        for key in ("period", "reportingPeriod", "comparisons"):
            if key in business_data:
                lines.extend(
                    _render_section(
                        _humanize_key(key),
                        business_data[key],
                        language,
                    )
                )

    # Demand Insights
    elif "demand" in normalized_feature:
        if language == "ar":
            lines.append("\nملخص الطلب والمخزون:")
        else:
            lines.append("\nDemand and Stock Overview:")

        rows = business_data.get("rows")

        if isinstance(rows, list):
            lines.extend(
                _render_section(
                    "تفاصيل المنتجات" if language == "ar"
                    else "Product Details",
                    rows,
                    language,
                    max_items=10,
                )
            )

        for key in (
            "from",
            "to",
            "coverageDays",
            "demandSource",
            "summary",
        ):
            if key in business_data:
                lines.extend(
                    _render_section(
                        _humanize_key(key),
                        business_data[key],
                        language,
                    )
                )

        # Explicitly preserve the current project's demand limitation.
        all_sources = json.dumps(
            business_data,
            ensure_ascii=False,
        ).lower()

        if "issue_out" in all_sources:
            if language == "ar":
                lines.append(
                    "\nملاحظة مهمة: مصدر الطلب الحالي يعتمد على "
                    "حركات ISSUE_OUT باعتبارها مؤشرًا بديلًا للطلب "
                    "المنفذ، وليس مبيعات مؤكدة. تكامل المبيعات لا يزال "
                    "قيد التنفيذ."
                )
            else:
                lines.append(
                    "\nImportant limitation: ISSUE_OUT stock movements "
                    "are currently used as a proxy for fulfilled demand, "
                    "not confirmed sales demand. Sales integration is "
                    "still pending."
                )

    # Generic fallback for a future feature or a different payload shape.
    else:
        lines.extend(
            _render_section(
                "البيانات المقدمة" if language == "ar"
                else "Supplied Business Data",
                business_data,
                language,
                max_items=15,
            )
        )

    if language == "ar":
        lines.append(
            "\nتنبيه: هذا شرح تجريبي مبني على القيم المقدمة فقط. "
            "لم يتم إعادة حساب المؤشرات أو اعتماد أي قرارات."
        )
    else:
        lines.append(
            "\nNote: This is a development-mode explanation based only "
            "on supplied values. No KPIs were recalculated and no "
            "business decisions were approved."
        )

    explanation = "\n".join(lines).strip()

    max_chars = getattr(settings, "ai_max_response_chars", 12000)

    if len(explanation) > max_chars:
        explanation = explanation[:max_chars].rstrip()

    return explanation


class ClaudeClient:
    def __init__(self):
        self._client: AsyncAnthropic | None = None

    def _get_client(self) -> AsyncAnthropic:
        if self._client is None:
            api_key = settings.anthropic_api_key

            if api_key is None or not api_key.get_secret_value().strip():
                raise ClaudeConfigurationError(
                    "ANTHROPIC_API_KEY is missing."
                )

            if not settings.anthropic_model.strip():
                raise ClaudeConfigurationError(
                    "ANTHROPIC_MODEL is missing."
                )

            self._client = AsyncAnthropic(
                api_key=api_key.get_secret_value(),
                timeout=settings.ai_request_timeout_seconds,
                max_retries=2,
            )

        return self._client

    async def generate_text(
        self,
        system_prompt: str,
        user_prompt: str,
        max_tokens: int | None = None,
    ) -> str:

        if not system_prompt.strip() or not user_prompt.strip():
            raise ClaudeResponseError("Prompts must not be empty.")

        configured_max_tokens = getattr(
            settings,
            "ai_max_output_tokens",
            1200,
        )

        if max_tokens is None:
            max_tokens = configured_max_tokens

        if max_tokens <= 0 or max_tokens > configured_max_tokens:
            raise ClaudeResponseError(
                "max_tokens is outside the configured limit."
            )

        # Dynamic Mock Mode: explain the actual supplied business data.
        if settings.ai_mock_mode:
            feature_name, business_data = _extract_business_data(
                user_prompt
            )

            language = "ar" if (
                "Requested response language: ar" in user_prompt
            ) else "en"

            return _build_mock_explanation(
                feature_name=feature_name,
                business_data=business_data,
                language=language,
            )

        # Real Anthropic API mode.
        client = self._get_client()

        try:
            response = await client.messages.create(
                model=settings.anthropic_model,
                max_tokens=max_tokens,
                system=system_prompt,
                messages=[
                    {
                        "role": "user",
                        "content": user_prompt,
                    }
                ],
            )

        except AnthropicError as exc:
            raise ClaudeProviderError(
                "The Anthropic provider request failed."
            ) from exc

        except Exception as exc:
            raise ClaudeProviderError(
                "An unexpected error occurred while contacting Anthropic."
            ) from exc

        text_blocks = [
            block.text
            for block in response.content
            if getattr(block, "type", None) == "text"
            and getattr(block, "text", "").strip()
        ]

        if not text_blocks:
            raise ClaudeResponseError(
                "Claude returned an empty response."
            )

        explanation = "\n".join(text_blocks).strip()

        max_chars = getattr(settings, "ai_max_response_chars", 12000)

        if len(explanation) > max_chars:
            raise ClaudeResponseError(
                "Claude response exceeds the configured character limit."
            )

        return explanation

    async def close(self):
        if self._client is not None:
            await self._client.close()
            self._client = None


claude_client = ClaudeClient()
