# Demand Forecasting checkpoint

The original acceptance below records V1. V2 passed isolated acceptance on 17 December 2026 with the four-view workspace, Croston SBA eligibility, a separate final audit when history allows, and a verified 420-day fixture cohort. Use the V2 checkpoint for the active result contract, measured errors and separate preview. [Demand Forecasting V2](DEMAND_FORECASTING_V2_CHECKPOINT.md)

## Scope and architecture

The forecasting workspace replaces the status page at `/demand-planning`. Existing Manager and Purchasing navigation and access apply. React uses the existing API client, BI components and Recharts. Spring Boot validates requests, reads scoped ERP facts in one repeatable-read transaction and then invokes FastAPI outside the database transaction. The Python route uses the existing internal bearer guard and Pydantic validation. It runs on the Python standard library and works with either AI provider mode without calling Anthropic or connecting to PostgreSQL. The isolated acceptance runtime used Python 3.14.7, FastAPI 0.165.1, Pydantic 2.14.4, Uvicorn 0.55.0 and Vite 6.4.6. NumPy was present in the development runtime. The models require only bounded scalar operations, so the milestone adds zero package dependencies and zero migrations.

## Demand definition and source audit

The forecast target is gross units recorded in `stock_movements` where `movement_type='ISSUE_OUT'`, `reference_type='SALES_FULFILMENT'` and quantity delta is negative. The date is the ledger posting timestamp converted to Africa/Cairo. The warehouse and product come from the issue. The fulfilment posting path creates that ledger record once per guarded issue. The calculation counts the ledger row and does not join it to invoices or add order quantities. V34 links the ledger to the inventory operation. This target deliberately measures recorded issues even when an invoice comes later or is missing.

| Source | Treatment |
|---|---|
| Sales orders and confirmations | Commercial intention and quantities reserved. Unfulfilled or cancelled quantities are outside this target. Order dates are not issue dates. |
| Fulfilment items | Source of the sales issue. The forecast uses its posted ledger counterpart to avoid double counting and to retain warehouse and time attribution. |
| Invoice lines | Financial evidence with later dates, partial billing and legacy coverage differences. Excluded. |
| Returns and credit notes | Separate return and finance events. Gross historical outbound units are not netted against returns. |
| Transfers, adjustments, receipts and opening entries | Excluded from demand. They can establish ledger presence and help reconstruct physical stock. In-transit, held and reserved stock does not add availability. |

A site has historical coverage from its first recorded stock movement for the product. Event-free days thereafter are zero **recorded issues**, under the assumption that the ledger was continuously used. Earlier or unobserved days are explicit `null`. For pooled scopes, the aggregate remains unknown until all included sites have evidence. The scope contains product stocking sites with a balance or ledger history, or the single explicitly selected site. Gaps in source-system operation after the first observation are not inferable from this ledger. Cairo dates are inclusive and cover at most 730 completed days. Weekly history uses consecutive seven-day blocks ending on the chosen cutoff. A leading partial week or a week containing an unknown date is marked unobserved.

When post-movement running balances stay nonnegative and the ledger sum reconciles to current physical stock, the service flags dates where a scoped site closed with zero physical stock. Other dates or sites with incomplete evidence are identified as unverified. The flag is for physical depletion at the close of day. It cannot detect lost sales, reservation-related availability throughout the day, or brief stockouts. The demand model does not infer censored units.

## Models and evaluation

Training uses the contiguous observed suffix ending at the cutoff. Four periods are required for even a limited baseline. Each candidate fits the same rolling-origin prefixes and predicts the subsequent held-out observations without refitting on them. No imputation, random split, look-ahead lags, feature scaling on test data, or provider output contributes to fitting. The same folds are used for all eligible candidates. Up to five origins are separated by half a test window rounded up, with at least three origins and eight observations in the earliest training prefix. With `n` usable buckets and `h` desired buckets, the test window is `min(h, max(1, floor((n−8)/2)))`. The chart displays the most recent prediction per date when folds overlap. The metric table scores every origin/lead prediction, including overlaps.

| Candidate | Implemented equation or logic |
|---|---|
| Naive | Every step uses the latest training observation, `ŷ(t+h)=y(t)`. Reference model. |
| Moving average | `ŷ=Σy/k` using at most seven recent training observations. |
| Single exponential smoothing | Initialize with first training observation, apply `l(t)=0.35·y(t)+0.65·l(t−1)` and forecast the final level. |
| Ridge trend | Fit at least 12 training observations and use at most the most recent 56. Center and scale time inside each train window, `xᵢ=(i−(n−1)/2)/n`. Intercept is mean demand. The slope is `Σxᵢ(yᵢ−ȳ)/(Σxᵢ²+0.002n)`. Extrapolate and clip at zero. |
| Seasonal naive | Daily candidate repeats the last complete seven-day cycle. Eligibility requires two daily cycles in every evaluated training prefix. Weekly yearly seasonality needs more training data than this workspace uses. |

`MAE=mean(abs(y−ŷ))` and `RMSE=sqrt(mean((y−ŷ)²))` measure units per bucket. `WAPE=100·Σabs(y−ŷ)/Σy` is unavailable when total actual demand is zero. `MAPE=100·mean(abs(y−ŷ)/y)` is unavailable if any actual is zero. Lowest held-out MAE wins, ties favor the earlier simpler candidate. With a shorter evaluation horizon than requested, only the lower-error naive or moving-average reference is selected and receives a limited-confidence label. With too few folds, a recent mean, or zero for all-zero data, receives a limited-confidence label and no reported test accuracy. The selected model is finally refit on the observed suffix.

The 90-day forecast requires at least 180 covered days, a full-horizon backtest, no known physical depletion, and WAPE at most 50% or all-zero observed history. The fold requirement can raise the usable minimum above 180 days. Other horizons can return a limited baseline. These are transparent eligibility heuristics for the workspace. Rolling folds may overlap and are used for model selection. No independent prediction-interval calibration or statement of out-of-sample coverage is provided.

## Advisory inventory calculations

Current stock comes from scoped `stock_balances`. Available equals on-hand less reserved, and requires operational selected warehouses and complete balance coverage within the active scope. The historical cutoff must be yesterday in Cairo for recommendations so the forecast starts today. The advice compares a live stock snapshot with a full first forecast day. It does not subtract issues that already took place today. Historical runs show current stock separately. Coverage is time until cumulative forecast demand consumes available units, up to the horizon. Shortage and suggested replenishment use the positive coverage gap over the horizon. Weekly blocks prorate uniformly for the last partial block and for lead-time calculations.

Lead-time demand sums forecast portions through the user-entered lead time. The reorder point adds a safety buffer when eligible, or shows lead-time demand alone. Safety stock is available for evaluated, level-model forecasts with complete daily history, reliable depletion evidence, no known depletion and a user-entered service level. It uses the positive difference between the empirical nearest-rank service-level quantile and mean of nonoverlapping lead-time totals. It requires at least `max(20, ceil(100/(100−service level percent)))` blocks and rejects a shift exceeding 20% of the larger split-half mean. The result is conditional on stable demand and fixed lead time. It does not estimate uncertain supplier delivery times. There is no automatic order, reservation, transfer or stock posting.

EOQ calls the existing `OptimizationService.solveEoq` adapter in-process. This calls the existing EOQ implementation with annualized expected units `365 × forecast total / horizon days` and both user-entered EGP cost assumptions. It requires a current, positive, evaluated forecast and at least 90 days of recent fitted data. It uses continuous EOQ `√(2DS/H)` and reports annual ordering and holding cost. Existing OR API roles and model behavior remain in effect.

## Result contract and boundaries

- `GET /api/v1/inventory/forecast/options` returns active catalog products, authorized warehouse choices and the last complete Cairo date.
- `POST /api/v1/inventory/forecast` takes `productId`, optional `warehouseId`, `from`, `to`, `frequency` (DAILY or WEEKLY), `horizon` (7, 30 or 90), optional `leadTimeDays`, `serviceLevel`, `orderingCost` and `holdingCost`.
- The response includes target, product/unit, contributing warehouses, inventory date and balances, observed/missing/depletion counts, limitations, optional EOQ, and `result` version `1.0`. The result contains `status`, `selectedModel`, `reason`, `history`, `forecast`, `total`, `models`, `evaluationStepDays`, `fitFrom`, `fitThrough`, `usableBuckets`, `intervals` and `inventoryPlan`. Each period carries its start, end, length and quantity. Each model carries metrics, dates, fold count and backtest data. An insufficient-data status retains provenance/history without substituting fabricated forecasts.
- Java sends `POST /ai/forecast` only calendar dates and numerical observations, aggregation/horizon, optional available quantity and lead/service assumptions and depletion quality indicators. Python receives no warehouse or product IDs, names or ERP records. Internal provider readiness and the legacy paid-capable demand-insights API are separate from this forecast path.
- Manager scope follows the existing demand service's company oversight. Purchasing sees only actively assigned warehouse records. Explicit inaccessible scopes yield 404, unsupported roles 403 and anonymous requests 401. Invalid inputs yield 400, and an unavailable Python forecast yields 503 without impacting ERP or the legacy planning endpoints. Other workspaces can later reuse this contract under their own authorization checks.

## Reproducing the isolated preview

From Windows CMD in the priority worktree, with the verified build already selected by `artifacts/academic-priority/forecast-build.txt`:

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
python -B verification\academic_priority\forecast_acceptance.py --fresh --alternate-ports --preview
```

Use `http://127.0.0.1:15890/login` and the local Mock OTP for `demo.manager@distribumind.test`. Open Intelligence → Demand planning. The runner checks that the alternate loopback endpoints are available and verifies the academic archive and disposable PGDATA. PostgreSQL uses 55490, Spring 18890, UI 15890, Python 18090 and Chrome acceptance 19890. Remove `--preview` for automated acceptance and screenshots. Ctrl+C stops only that runner's owned services. The persistent academic demo keeps its own ports and build pointer.

To prepare a new build from source when required, use a new build directory under priority artifacts. From the same CMD prompt with Maven, Java and frontend dependencies available:

```cmd
set "FORECAST_BUILD=%CD%\artifacts\academic-priority\forecast-local"
mkdir "%FORECAST_BUILD%\target"
xcopy Backend\src "%FORECAST_BUILD%\backend\src\" /E /I /Y
copy /Y Backend\pom.xml "%FORECAST_BUILD%\backend\pom.xml"
call mvn -f "%FORECAST_BUILD%\backend\pom.xml" -DskipTests package
copy /Y "%FORECAST_BUILD%\backend\target\distribumind-backend-0.1.0.jar" "%FORECAST_BUILD%\target\"
pushd Frontend
set "VITE_API_BASE_URL=http://127.0.0.1:18890"
call npm run build -- --outDir "%FORECAST_BUILD%\frontend-dist-alternate"
popd
> "artifacts\academic-priority\forecast-build.txt" echo %FORECAST_BUILD%
```

## Current verification

The backend production package built and passed 30 focused Java tests covering forecast validation and EOQ reuse, the internal client, OR, financial calculation and aging, and Mock OTP. Frontend lint, the isolated production build and all 24 frontend tests passed. The 17 selected Python tests passed, including 10 forecasting tests and 7 existing Assistant contract tests.

### Isolated ERP and Chrome acceptance

On 17 December 2026 the runner restored the archived academic dataset by verified SHA-256 and checked the application package contained the unchanged V1–V39 and V44–V46 chain. It independently reconciled issue history and available inventory against PostgreSQL. Forecast, advice, role boundaries, insufficient-data UI, edit invalidation, charts and model comparison passed in authenticated Chrome. An anonymous request got 401, ordinary Admin got 403, an unassigned Purchasing user and an explicit other-warehouse request got 404, and an assigned Purchasing user could forecast the permitted site. Stopping the runner's Python child returned 503 for forecasting, and the core dashboard still returned 200. Stock, movement, sales, invoices, delivery, purchasing, payments, returns and transfer fingerprints were preserved. The only fixture authorization write was a temporary warehouse assignment in the restored copy.

The verified product was DM-0008 Mineral Water at Cairo Distribution Center. The 18 September–16 December window contained 24 recorded issues, 45 observed and 45 unknown days, with historical depletion unverified. Current stock was 388 on hand and 8 reserved, leaving 380 available. The seven-day naive estimate was 0 units with MAE 1.0286, RMSE 3.5132 and WAPE 100% on the held-out folds. The UI identifies the high error. The 30-day weekly moving-average baseline was 17.14 units, with six usable weekly blocks and no defensible comparison metrics. The 90-day fixture lacked sufficient evidence. Safety stock and prediction intervals were unavailable for this ERP example. Synthetic tests independently demonstrate eligible safety stock, a 90-day forecast and the seasonal candidate on adequate histories.

The test runner used a disposable Chrome profile and loopback only. Chrome's GPU process could not start within the Windows execution sandbox, so this runner starts headless Chrome with its browser sandbox disabled for the isolated test. The mobile screenshot was inspected at 390 pixels.

Evidence from `bi-verify-e3dbe632cc`: [API results and assertions](../artifacts/academic-priority/bi-verify-e3dbe632cc/forecast-results.json), [desktop](../artifacts/academic-priority/bi-verify-e3dbe632cc/forecast-desktop.png), [backtesting and model comparison](../artifacts/academic-priority/bi-verify-e3dbe632cc/forecast-backtesting.png), [inventory recommendations](../artifacts/academic-priority/bi-verify-e3dbe632cc/forecast-inventory.png), [mobile](../artifacts/academic-priority/bi-verify-e3dbe632cc/forecast-mobile.png), and [insufficient data](../artifacts/academic-priority/bi-verify-e3dbe632cc/forecast-insufficient.png).

## Remaining work

Production calibration requires longer, representative fulfilment history, verified service interruptions and recorded stockout exposure. Prediction intervals need independent calibration and coverage checks. The academic archive cannot validate demand forecast quality for a real warehouse. Integration with Assistant, Dashboard or What-If and replacing the persistent presentation build remain separate work.

### Mathematical evidence from deterministic synthetic fixtures

| Fixture | Horizon | Selected | MAE | RMSE | WAPE | Naive MAE |
|---|---:|---|---:|---:|---:|---:|
| 240 days at 10 units/day | 90 days | Naive | 0 | 0 | 0% | 0 |
| 99 increasing days | 7 days | Ridge trend | 0.7385 | 0.7400 | 0.84% | 4.0000 |
| 99 decreasing days | 7 days | Ridge trend | 0.7385 | 0.7400 | 6.15% | 4.0000 |
| Twelve identical seven-day cycles | 7 days | Seasonal naive | 0 | 0 | 0% | 9.3714 |
| Fifteen cycles of three zeros and a 9-unit issue | 7 days | Naive | 2.5714 | 4.8107 | 100% | 2.5714 |
| 45 days with zero issues | 7 days | Naive | 0 | 0 | Unavailable | 0 |

Fixtures exercise missing observations, insufficient data, clipped predictions, service-level eligibility, date validation, the exact metric equations and test-data isolation. For the leakage check, changing the final held-out observation does not change the prediction issued for that date. The intermittent test illustrates that selection can still leave high error when observations are sparse. These figures measure fixture behavior under the documented folds.

### Changed files

| Area | Files |
|---|---|
| Python | `AI-Service/app/main.py`, `AI-Service/app/routers/forecast.py`, `AI-Service/app/services/forecasting.py`, `AI-Service/test_forecasting.py` |
| Spring | `Backend/src/main/java/com/distribumind/modules/planning/presentation/controller/ForecastController.java`, `planning/presentation/dto/ForecastDtos.java`, `planning/application/service/ForecastService.java`, `planning/infrastructure/persistence/repository/ForecastHistoryRepository.java` (same modules directory), `modules/optimization/OptimizationService.java`, `shared/integration/AiServiceClient.java` |
| React | `Frontend/src/features/modules/ModulePage.jsx`, `DemandForecastingDevelopment.jsx`, `demandForecasting.css`, `forecastPresentation.js`, `forecastPresentation.test.js` (same directory) |
| Verification | `Backend/src/test/java/com/distribumind/shared/integration/AiServiceClientTest.java`, `Backend/src/test/java/com/distribumind/modules/planning/application/service/ForecastServiceTest.java`, `verification/academic_priority/forecast_acceptance.py` |
| Handover | `docs/DEMAND_FORECASTING_CHECKPOINT.md`, `DISTRIBUMIND_ACADEMIC_RELEASE_ROADMAP.md`, `DISTRIBUMIND_ACADEMIC_PRIORITY_HANDOVER.md`, `DEMO_GUIDE.md` |

