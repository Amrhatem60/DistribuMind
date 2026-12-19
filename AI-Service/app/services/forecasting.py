"""Deterministic forecasts from a bounded, chronological ERP series."""

from datetime import timedelta
from math import ceil, sqrt
from statistics import fmean

NAIVE, AVERAGE, SMOOTH, RIDGE, SEASONAL = (
    "Naive", "Moving average", "Exponential smoothing", "Ridge trend", "Seasonal naive"
)
MIN_TRAIN = {NAIVE: 1, AVERAGE: 3, SMOOTH: 4, RIDGE: 12}
SBA = "Croston SBA"
SBA_ALPHA = 0.15
ALPHA = 0.35
RIDGE_PENALTY = 0.002


def predict(model, history, steps, season):
    if model == NAIVE:
        return [history[-1]] * steps
    if model == AVERAGE:
        return [fmean(history[-min(7, len(history)):])] * steps
    if model == SMOOTH:
        level = history[0]
        for observed in history[1:]:
            level = ALPHA * observed + (1 - ALPHA) * level
        return [level] * steps
    if model == SEASONAL:
        return [history[-season + i % season] for i in range(steps)]
    if model == SBA:
        arrivals = [(i, value) for i, value in enumerate(history) if value > 0]
        first, size = arrivals[0]
        interval = first + 1
        previous = first
        for index, value in arrivals[1:]:
            size += SBA_ALPHA * (value - size)
            interval += SBA_ALPHA * (index - previous - interval)
            previous = index
        return [(1 - SBA_ALPHA / 2) * size / interval] * steps

    # Fit a local trend with one time feature centered/scaled on the training window.
    history = history[-56:]
    n = len(history)
    center = (n - 1) / 2
    x = [(i - center) / n for i in range(n)]
    intercept = fmean(history)
    slope = sum(a * (y - intercept) for a, y in zip(x, history)) / (
        sum(a * a for a in x) + n * RIDGE_PENALTY
    )
    return [max(0.0, intercept + slope * (n + i - center) / n) for i in range(steps)]


def metrics(actual, predicted):
    errors = [abs(a - b) for a, b in zip(actual, predicted)]
    total = sum(actual)
    return {
        "mae": fmean(errors), "rmse": sqrt(fmean(e * e for e in errors)),
        "wape": sum(errors) / total * 100 if total else None,
        "mape": fmean(e / a * 100 for a, e in zip(actual, errors)) if all(actual) else None,
    }


def aggregate(observations, width):
    # Anchor complete blocks at the history end; do not turn a partial block into a full period.
    start = len(observations) % width
    blocks = ([observations[:start]] if start else []) + [
        observations[i:i + width] for i in range(start, len(observations), width)
    ]
    return [
        {"date": block[0].date, "through": block[-1].date, "days": len(block),
         "observedDays": sum(d.quantity is not None for d in block),
         "zeroDays": sum(d.quantity == 0 for d in block),
         "quantity": sum(d.quantity for d in block)
         if len(block) == width and all(d.quantity is not None for d in block) else None}
        for block in blocks
    ]


def evaluate(name, series, origins, steps, season, days, width):
    actual, estimated = [], []
    totals, predicted_totals = [], []
    chart = {}
    for origin in origins:
        predictions = predict(name, [p["quantity"] for p in series[:origin]], steps, season)
        fold_actual, fold_predicted = [], []
        for point, forecast in zip(series[origin:origin + steps], predictions):
            last = len(fold_actual) == steps - 1
            factor = (days - (steps - 1) * width) / width if last else 1
            fold_actual.append(point["quantity"] if factor == 1 else sum(point["daily"][:days % width]))
            fold_predicted.append(forecast * factor)
            chart[point["date"]] = {
                "date": point["date"], "through": point["date"] + timedelta(days=(days % width if factor < 1 else width) - 1),
                "actual": fold_actual[-1], "predicted": fold_predicted[-1],
            }
        actual.extend(fold_actual)
        estimated.extend(fold_predicted)
        totals.append(sum(fold_actual))
        predicted_totals.append(sum(fold_predicted))
    horizon_metrics = metrics(totals, predicted_totals)
    return {
        "name": name, **metrics(actual, estimated),
        "trainFrom": series[0]["date"], "firstTrainThrough": series[origins[0] - 1]["through"],
        "testFrom": series[origins[0]]["date"], "testThrough": next(reversed(chart.values()))["through"],
        "folds": len(origins), "evaluatedPoints": len(actual),
        "horizonMae": horizon_metrics["mae"], "horizonWape": horizon_metrics["wape"],
        "backtest": list(chart.values()),
    }


def coverage(future, available):
    if available <= 0:
        return 0.0
    remaining = available
    elapsed = 0
    for point in future:
        amount = point["quantity"]
        if amount > remaining:
            return elapsed + point["days"] * remaining / amount
        remaining -= amount
        elapsed += point["days"]
    return None  # No exhaustion inside the forecast horizon.


def planning(request, future, history, selected, status):
    if request.available is None:
        return None
    days = request.horizon
    demand = sum(p["quantity"] for p in future)
    available = request.available
    lead = request.leadTimeDays
    coverage_days = coverage(future, available)
    result = {
        "stockCoverageDays": coverage_days,
        "coverageAtLeastDays": days if coverage_days is None else None,
        "shortage": max(0.0, demand - available),
        "replenishment": max(0.0, demand - available),
        "remainingAfterHorizon": max(0.0, available - demand),
        "leadTimeDemand": None, "safetyStock": None, "reorderPoint": None,
        "reorderNow": None, "safetyStockMethod": None,
    }
    if lead is None or lead > days:
        return result

    elapsed = 0
    lead_demand = 0.0
    for point in future:
        take = min(lead - elapsed, point["days"])
        lead_demand += take * point["quantity"] / point["days"]
        elapsed += take
        if elapsed == lead:
            break

    # Only estimate a buffer for stable, fully observed, uncensored daily history.
    scale = request.serviceLevel
    counts = [p["quantity"] for p in history]
    buffer = None
    eligible = (scale is not None and status == "FORECAST" and selected in {NAIVE, AVERAGE, SMOOTH}
                and request.frequency == "DAILY" and request.stockoutEvidenceComplete
                and request.stockoutDays == 0 and all(v is not None for v in counts))
    if eligible:
        blocks = [sum(counts[i:i + lead]) for i in range(len(counts) % lead, len(counts), lead)]
        required = max(20, ceil(100 / (100 - scale)))
        if len(blocks) >= required:
            mid = len(blocks) // 2
            first, second = fmean(blocks[:mid]), fmean(blocks[mid:])
            if abs(first - second) <= 0.2 * max(first, second):
                # Empirical lead-time demand quantile, conditional on stable future demand.
                target = sorted(blocks)[ceil(scale / 100 * len(blocks)) - 1]
                buffer = max(0.0, target - fmean(blocks))
                result["safetyStockMethod"] = f"Empirical {scale:g}% quantile of {len(blocks)} nonoverlapping lead-time totals minus their mean."
    reorder = lead_demand if buffer is None else lead_demand + buffer
    result.update(leadTimeDemand=lead_demand, safetyStock=buffer, reorderPoint=reorder,
                  reorderBasis="LEAD_TIME_ONLY" if buffer is None else "WITH_SAFETY_STOCK",
                  reorderNow=available <= reorder and reorder > 0)
    return result


def forecast(request):
    width = 1 if request.frequency == "DAILY" else 7
    season = 7 if width == 1 else 52
    history = aggregate(request.observations, width)
    daily = {point.date: point.quantity for point in request.observations}
    first = 0
    for i, point in enumerate(history):
        if point["quantity"] is None:
            first = i + 1
    series = [{**point, "daily": [daily[point["date"] + timedelta(days=i)] for i in range(width)]}
              for point in history[first:]]
    quantity = [p["quantity"] for p in series]
    n = len(series)
    steps = ceil(request.horizon / width)
    result = {
        "methodVersion": "1.0", "status": "INSUFFICIENT_DATA", "selectedModel": None,
        "history": history, "forecast": [], "models": [], "total": None, "inventoryPlan": None,
        "evaluationStepDays": None, "fitFrom": series[0]["date"] if series else None,
        "fitThrough": series[-1]["through"] if series else None,
        "usableBuckets": n,
        "revision": "2.0", "confidence": "UNAVAILABLE", "confidenceReasons": [],
        "modelEligibility": [], "holdout": None, "selectionMetric": None,
        "reason": "At least four consecutive observed periods ending at the selected date are required.",
        "intervals": "Unavailable. Model-selection errors are not independent calibration data.",
    }
    if n < 4:
        result["modelEligibility"] = [{"name": name, "reason": "Fewer than four consecutive complete periods."}
                                      for name in (*MIN_TRAIN, SEASONAL, SBA)]
        return result

    # Use the same folds for every candidate, including the baseline.
    eval_steps = min(steps, max(1, (n - 8) // 2))
    stride = max(1, ceil(eval_steps / 2))
    # Reserve a final, non-overlapping audit only when three full selection folds still fit.
    audit_start = n - steps if n >= 16 + 4 * steps else None
    stop = audit_start if audit_start is not None else n
    if audit_start is not None:
        eval_steps, stride = steps, steps
    origins = list(range(stop - eval_steps, 7, -stride))[:5][::-1]
    eligible = []
    train = quantity[:origins[0]] if len(origins) >= 3 else []
    hits = sum(value > 0 for value in train)
    intermittent = hits >= 4 and len(train) / hits >= 1.32
    for name, size in {**MIN_TRAIN, SEASONAL: 2 * season, SBA: 12}.items():
        if not train:
            reason = "Fewer than three comparable evaluation origins."
        elif name == SEASONAL and width != 1:
            reason = "Weekly yearly seasonality is outside the supported history length."
        elif len(train) < size:
            reason = f"Requires at least {size} periods in every fitting prefix."
        elif name == SBA and not intermittent:
            reason = "Requires at least four nonzero periods and mean inter-demand interval of at least 1.32 periods."
        else:
            reason = None
        eligible.append({"name": name, "reason": reason})
    result["modelEligibility"] = eligible
    model = AVERAGE if sum(quantity) > 0 else NAIVE
    status = "LIMITED_BASELINE"
    rationale = "Recent average (or zero for all-zero history). There are too few held-out origins for a comparison."
    if len(origins) >= 3:
        evaluated_days = min(request.horizon, eval_steps * width)
        scores = [evaluate(m["name"], series, origins, eval_steps, season, evaluated_days, width)
                  for m in eligible if m["reason"] is None]
        key = "horizonMae" if intermittent else "mae"
        best = min(scores, key=lambda row: round(row[key], 9))
        model = best["name"]
        status = "FORECAST" if eval_steps == steps else "LIMITED_BASELINE"
        if status == "LIMITED_BASELINE":
            # Long extrapolations from a short backtest use a level baseline.
            model = min(scores[:2], key=lambda row: round(row[key], 9))["name"]
        rationale = (f"Lowest rolling-origin {'horizon-total MAE' if intermittent else 'period MAE'} among eligible candidates. Ties favor simpler candidates."
                     if status == "FORECAST" else
                     "The backtest covers a shorter horizon. Selected the lower-error level baseline.")
        result.update(models=scores, evaluationStepDays=evaluated_days, selectionMetric=key)
        if audit_start is not None:
            result["holdout"] = evaluate(model, series, [audit_start], steps, season, request.horizon, width)
        if request.horizon == 90:
            score = result["holdout"] or best
            signal = sum(quantity) == 0 or (score["horizonWape"] is not None and score["horizonWape"] <= 50)
            if status != "FORECAST" or not signal or n * width < 180 or request.stockoutDays:
                result["reason"] = "The 90-day horizon requires at least 180 observed days, full-horizon evaluation, no known depletion, and held-out WAPE at most 50% (or stable all-zero history)."
                return result
    elif request.horizon == 90:
        result["reason"] = "There is not enough recent history to evaluate the 90-day horizon."
        return result

    start = request.observations[-1].date + timedelta(days=1)
    projections = []
    for i, estimate in enumerate(predict(model, quantity, steps, season)):
        date = start + timedelta(days=i * width)
        days = min(width, request.horizon - i * width)
        projections.append({"date": date, "through": date + timedelta(days=days - 1),
                            "days": days, "quantity": estimate * days / width})
    selected_score = next((row for row in result["models"] if row["name"] == model), None)
    evidence = result["holdout"] or selected_score
    confidence_reasons = []
    if status == "LIMITED_BASELINE":
        confidence_reasons.append("There is no full-horizon model comparison.")
    if len(series) * width < len(request.observations) * .85:
        confidence_reasons.append("Less than 85% of the selected calendar was usable for fitting.")
    if request.stockoutDays or not request.stockoutEvidenceComplete:
        confidence_reasons.append("Stockout effects are present or unverified.")
    if evidence is not None and (evidence["horizonWape"] is None or evidence["horizonWape"] > 50):
        confidence_reasons.append("Horizon WAPE exceeds 50% or has no positive actual denominator.")
    confidence = "LIMITED" if confidence_reasons else "EVALUATED"
    plan = planning(request, projections, history, model, status)
    if plan is not None:
        plan["confidence"] = confidence
        if confidence == "LIMITED":
            plan["reorderNow"] = None
    result.update(status=status, selectedModel=model, reason=rationale, confidence=confidence,
                  confidenceReasons=confidence_reasons,
                  forecast=projections, total=sum(p["quantity"] for p in projections),
                  inventoryPlan=plan)
    return result

