# Demand Forecasting V2 checkpoint

## V1 to V2

V2 keeps the Manager and Purchasing route, Java authorization, Spring-to-FastAPI token, PostgreSQL warehouse selection, five V1 models and the existing EOQ solver. The workspace now separates Forecast Overview, Model Analysis, Inventory Planning and Data Quality. The original academic demo and V1 preview are separate deployments.

| Area | V1 | V2 |
|---|---|---|
| Models | Naive, moving average, exponential smoothing, ridge trend, seasonal naive | Same five, plus Croston SBA when the earliest evaluation training prefix qualifies |
| Selection | Rolling period-level MAE | Comparable rolling folds. Intermittent demand uses horizon-total MAE, matching replenishment decisions. A separate final chronological holdout is available when enough history remains |
| Weekly totals | Partial future windows used a pro-rated full-week prediction | Same future convention. Evaluation now compares the exact observed days in the last partial week against the pro-rated prediction |
| Confidence | Evaluated, baseline or insufficient status, with quality disclosures | Separate confidence labels and reasons, shortlist eligibility, holdout provenance, and conditional reorder signals |
| Inventory | Available stock, gap, coverage, reorder point and EOQ | Projected remainder, confirmed open and reserved demand, authorized incoming supply and horizon-dated receipts shown separately |
| Evidence | Sparse restored ERP data and mathematical test arrays | Same restored ERP evidence plus a labeled deterministic 420-day cohort covering six patterns |

## Data and forecast methodology

Historical target remains negative `ISSUE_OUT` ledger rows with `reference_type='SALES_FULFILMENT'`, dated in Cairo and counted once by warehouse and product. Invoice, order, return, transfer and cancellation rows do not add issued units. The request selects one product in its current catalog unit. Existing ledger records must share that product's stock unit for meaningful comparisons. No cross-product or carton/piece conversion is inferred.

A day is missing before its eligible site has ledger evidence. An event-free day after the first recorded movement is zero recorded issues, conditional on continuous ledger use. A pooled date is unknown until all contributing sites have evidence. Daily coverage separates observed positives, observed zeros and missing dates. Physical depletion is inferred from reconciled end-of-day ledger balances. A known or unverified stockout can hide unmet demand. The model estimates recorded issues.

Daily periods and complete seven-day history blocks end on the selected cutoff. Partial leading blocks stay unknown for fitting. The history caps at 730 completed Cairo days. Horizons are 7, 30 and 90 days. A partial future week is spread uniformly across the included days. Backtests use actual daily issues for that part of the week. Monthly model aggregation is outside this contract. The Data Quality tab uses calendar months for coverage presentation.

### Candidate formulas

- **Naive** repeats the final observed quantity. **Moving average** repeats the mean of up to the last seven periods.
- **Exponential smoothing** updates level `L = 0.35 × y + 0.65 × Lprevious`. Initialize with the first training observation.
- **Ridge trend** centers and scales time within up to 56 recent training observations. Slope is `Σx(y−ȳ)/(Σx² + 0.002n)`. Extrapolate from intercept `ȳ` and floor at zero.
- **Seasonal naive** repeats the most recent seven-day cycle. Every daily training prefix needs at least two cycles. No weekly annual model is fitted.
- **Croston SBA** uses positive event sizes and the number of periods between events. Smooth both with `α = 0.15`, initializing the gap with the first event's one-based position in the fitting prefix. The adjusted point forecast is `(1−α/2) × level(size)/level(gap)`. At least 12 training periods, four positive events and average inter-demand interval of at least 1.32 periods in the earliest selection prefix are required. These local eligibility gates keep the candidate off smooth/insufficient series. SBA assumes a recurring rate and can miss changes in demand incidence. [SBA bias correction reference](https://pkg.robjhyndman.com/forecast/reference/croston_model.html)

### Validation and confidence

All candidates fit the same chronological prefixes. Up to five rolling origins are used. A final non-overlapping holdout is reserved only if `n ≥ 16 + 4h`, where `h` is the requested number of aggregation buckets. The selection windows then use a stride of `h` and end before the audit block. After choosing the model, audit its predictions on the untouched block and refit through the selected cutoff for future projections. Shorter histories use proportionate V1-style rolling origins and can fall back to a level baseline when the evaluation cannot cover the horizon. A history with fewer than four complete consecutive buckets is unavailable. Per-period MAE, RMSE, WAPE and MAPE remain available subject to their mathematical denominators. For intermittent history, horizon-total MAE scores the absolute errors in summed units per test window.

Limited-confidence explanations include incomplete comparison windows, less than 85% usable selected history, observed or unverified depletion, and horizon WAPE above 50% or undefined. The 90-day gate still requires at least 180 usable days, full-horizon evaluation, no known depletion and horizon WAPE at most 50% or stable all-zero demand. Confidence labels express evidence coverage and error thresholds. They do not estimate probabilities. No prediction intervals are shown because neither the current sample nor one audit block provides independent calibration.

## Inventory and contract

Available stock = sellable on hand − reserved. Coverage consumes the forecast over time. Projected shortage and unconstrained replenishment estimate = `max(0, horizon demand − available)`. Potential excess shows `max(0, available − horizon demand)` before future receipts. The latter is projected residual stock, not a commercial overstock classification. Inventory advice uses a current snapshot when the cutoff is yesterday. The first forecast day is a full day. Already posted intraday issues are not subtracted from that forecast point.

Forecast demand, confirmed open demand and incoming authorized supply stay separate. Confirmed outstanding = positive ordered less fulfilled for `CONFIRMED` and `PARTIALLY_FULFILLED`. Reserved toward open demand is capped per line by its remaining units. The difference is unreserved confirmed demand. Active receiving-plan allocations under approved and partially received POs contribute positive remaining receiving authority. The dated subset uses expected PO date from today through the horizon. Proposed/draft receipts are excluded. Expected dates do not guarantee arrival. Reservations are already removed from availability and open sales are not added to modeled demand. Planned receipts are not netted against the gap.

Lead-time demand is forecast demand through the entered fixed lead time. The reorder point displays lead-time demand alone when safety stock is unavailable. With an eligible service-level assumption it adds the documented V1 empirical buffer from stable nonoverlapping lead-time totals. Limited confidence suppresses a definitive reorder signal. EOQ reuses the existing service and eligible annualized forecast plus entered cost assumptions. The view remains advisory.

The public endpoints remain `GET /api/v1/inventory/forecast/options` and `POST /api/v1/inventory/forecast`. V2 adds top-level `coverage` (daily observed, zero and depletion flags) and `commitments`. Existing properties and statuses remain. Numerical `result` retains `methodVersion: "1.0"` and adds `revision: "2.0"`, `confidence`, `confidenceReasons`, `selectionMetric`, `modelEligibility`, `holdout`, horizon error metrics and planning residual/reorder basis. Python receives only the existing minimized numerical features and date sequence from Spring. ERP identifiers, orders, and supplier identities are handled only on the Java side. Forecasting makes no Anthropic request.

## Windows CMD preview

From the priority worktree with the verified package selected by `artifacts/academic-priority/forecast-v2-build.txt`:

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
python -B verification\academic_priority\forecast_v2_acceptance.py --fresh --preview
```

Open `http://127.0.0.1:15894/login` and use the disposable Manager credentials supplied in the printed `preview-login.txt` path. Choose Intelligence → Demand planning. Use DM-0008 at Cairo for the sparse restored ERP sample, or FX2-STABLE at Cairo with a 420-day range and 30-day horizon to show sufficient-history behavior. The V2 runtime uses PostgreSQL 55494, API 18894, Python 18094 and Chrome 19894. Ctrl+C stops the processes owned by this runner. The earlier preview remains on its own loopback listeners. Omit `--preview` for authenticated automated acceptance. [Separate preview startup and Manager login check](../artifacts/academic-priority/forecast-v2-1ba72eef98/preview-check.txt)

## Verification and handover

**Accepted in isolation on 17 December 2026.** Thirty focused Java tests, 20 Python tests including 13 forecasting cases, and 25 frontend tests passed. ESLint and both production packages passed. The runner verified the restored archive hash, V1–V39 and V44–V46 migration bytes and the new PostgreSQL identity on port 55494. The V1 preview listeners on ports 15890, 18890, 18090 and 55490 kept the same owning processes.

The separate fixture creates sales orders, fulfilled lines, matching immutable issue movements and valuation operations, reconciled sellable balances, a confirmed reserved order, and approved versus proposed purchase allocations. It verifies ledger quantity, valuation and reservations before exercising the read-only workspace. Sparse ERP history stays unchanged. The sparse fixture exposed 45 observed days (43 observed zeros), 45 missing days and unverified depletion in all 90 calendar days. The low-stock/depletion sample had eight known end-of-day zero balances. It correctly showed zero stock coverage and withheld a reorder signal when the model estimated zero recorded issues during depletion. The separate missing-history sample projected a 146.87-unit shortage before receipts, with a limited-confidence label.

| Verified case | Horizon | Selected model | Expected units | Selection MAE per bucket | Independent holdout WAPE on horizon total |
|---|---:|---|---:|---:|---:|
| Sparse restored ERP, Cairo Mineral Water | 7 d | Naive | 0.00 | 0.429 | 100.00% |
| Synthetic stable excess stock | 30 d | Ridge trend | 298.36 | 0.684 | 0.55% |
| Synthetic growth | 30 d | Ridge trend | 860.74 | 0.728 | 0.20% |
| Synthetic weekly seasonality | 90 d | Seasonal naive | 926.00 | 0.000 | 0.00% |
| Synthetic intermittent demand | 30 d | Moving average | 42.86 | 2.090 | 9.09% |
| Synthetic depleted stock | 7 d | Naive | 0.00 | 0.000 | Unavailable |
| Synthetic missing opening history, weekly | 30 d | Ridge trend | 164.87 | 0.964 | 1.40% |

On the intermittent fixture, rolling horizon-total MAE was **39.60** for Naive, **5.55** for Croston SBA and **4.97** for the selected moving average. Thus SBA improved over Naive while the selection policy retained the stronger candidate on these folds. The stable fixture reconciled **900 on hand − 7 reserved = 893 available**. Seven confirmed open units were fully reserved. The **60** authorized incoming units were dated in the horizon and the **400** proposed units were excluded. The resulting projected residual stock was **594.64** before receipts, with an EOQ of **602.50 units** using the entered costs. No safety buffer was reported for the selected trend model.

Authenticated Chrome exercised all four tabs at desktop and 390 px, filter changes, an insufficient-data endpoint response and a service outage. Anonymous access returned 401, Admin returned 403, Purchasing got 404 for another warehouse and 200 for the assigned warehouse. Stopping only the runner's Python child produced forecast 503 while Dashboard continued returning 200. Before/after fingerprints of restored stock, stock movements, sales orders, invoices, delivery plans, purchase orders, payments, returns and transfers were identical. The browser used a fresh profile in headless mode with sandboxing disabled for the isolated Windows test. [Recorded responses and assertions](../artifacts/academic-priority/forecast-v2-4a775b4bb6/forecast-v2-results.json)

| View | Sparse restored ERP | Sufficient synthetic history |
|---|---|---|
| Forecast Overview | [Desktop](../artifacts/academic-priority/forecast-v2-4a775b4bb6/sparse-desktop-overview.png) · [Mobile](../artifacts/academic-priority/forecast-v2-4a775b4bb6/sparse-mobile-overview.png) | [Desktop](../artifacts/academic-priority/forecast-v2-4a775b4bb6/rich-desktop-overview.png) · [Mobile](../artifacts/academic-priority/forecast-v2-4a775b4bb6/rich-mobile-overview.png) |
| Model Analysis | [Desktop](../artifacts/academic-priority/forecast-v2-4a775b4bb6/sparse-desktop-models.png) · [Mobile](../artifacts/academic-priority/forecast-v2-4a775b4bb6/sparse-mobile-models.png) | [Desktop](../artifacts/academic-priority/forecast-v2-4a775b4bb6/rich-desktop-models.png) · [Mobile](../artifacts/academic-priority/forecast-v2-4a775b4bb6/rich-mobile-models.png) |
| Inventory Planning | [Desktop](../artifacts/academic-priority/forecast-v2-4a775b4bb6/sparse-desktop-inventory.png) · [Mobile](../artifacts/academic-priority/forecast-v2-4a775b4bb6/sparse-mobile-inventory.png) | [Desktop](../artifacts/academic-priority/forecast-v2-4a775b4bb6/rich-desktop-inventory.png) · [Mobile](../artifacts/academic-priority/forecast-v2-4a775b4bb6/rich-mobile-inventory.png) |
| Data Quality | [Desktop](../artifacts/academic-priority/forecast-v2-4a775b4bb6/sparse-desktop-quality.png) · [Mobile](../artifacts/academic-priority/forecast-v2-4a775b4bb6/sparse-mobile-quality.png) | [Desktop](../artifacts/academic-priority/forecast-v2-4a775b4bb6/rich-desktop-quality.png) · [Mobile](../artifacts/academic-priority/forecast-v2-4a775b4bb6/rich-mobile-quality.png) |

## Changed files

- Python engine and tests: `AI-Service/app/services/forecasting.py` and `AI-Service/test_forecasting.py`.
- Java read-only integration: `Backend/src/main/java/com/distribumind/modules/planning/presentation/dto/ForecastDtos.java`, `Backend/src/main/java/com/distribumind/modules/planning/application/service/ForecastService.java`, `Backend/src/main/java/com/distribumind/modules/planning/infrastructure/persistence/repository/ForecastHistoryRepository.java` and `Backend/src/test/java/com/distribumind/modules/planning/application/service/ForecastServiceTest.java`.
- React: `Frontend/src/features/modules/DemandForecastingDevelopment.jsx`, `demandForecasting.css`, `forecastPresentation.js` and `forecastPresentation.test.js` in the same directory.
- Isolated verification: `verification/academic_priority/forecast_v2_fixtures.sql`, `forecast_v2_acceptance.py` and `or_workspace.py` in the same directory. The shared runner option lets V2 use its own credentials and leaves the V1 and persistent OTP guard unchanged.
- Documentation: this checkpoint, `docs/DEMAND_FORECASTING_CHECKPOINT.md` and `DISTRIBUMIND_ACADEMIC_RELEASE_ROADMAP.md`.

## Remaining limitations

Recorded issues cannot measure lost sales or unconstrained demand. Data from the restored archive and deterministic fixtures cannot establish commercial accuracy or interval coverage. Current commitment dates are informational. Long-horizon demand, stockout exposure, missed transactions and unit changes need reliable production history before stronger claims are possible. Future consumers can use the V2 result contract under their own authorization. Assistant, Dashboard, OR and What-If integrations are outside this milestone.
