# Enhanced What-If Analysis V2 checkpoint

## Entry gate · 18 December 2026

The V2 Assistant checkpoint, isolated PostgreSQL and Chrome evidence, and current branch `feature/academic-priority-features` were verified. Its 38 Java tests, 21 Python tests, 25 frontend tests and authenticated acceptance passed. Existing forecasting preview listeners on 15890/18890/18090/55490 and 15894/18894/18094/55494 were identified before starting. What-If V2 will use the unused loopback ports 15896, 18896, 18096, 55496 and 19896.

## Implementation and acceptance status

The new comparison endpoint and React workspace passed isolated acceptance. They use the existing immutable JSONB snapshot fields. Scenario detail, list, calculation and explanation lookups now require the current Manager's ownership. The six existing models remain available in the workspace.

## Calculation contract

- **Sales and profitability** uses manual assumptions or issued invoice lines for one product and optional warehouse. Revenue is quantity times effective selling price after the entered discount. COGS is quantity times product cost. Gross contribution is revenue less COGS. Margin uses revenue as denominator. Scenario operating profit additionally deducts explicit fixed and variable operating costs. Break-even divides fixed costs by positive operating contribution per unit and rounds up. Contribution-preserving quantity divides positive baseline gross contribution by positive alternative contribution per unit and rounds up.
- **Inventory and procurement** use a manual reference or a fresh server-side Forecasting V2 result limited to one authorized product and warehouse. Alternatives can change demand by absolute quantity or a percentage and vary purchase quantities, unit cost, ordering, holding and lead-time assumptions. Coverage divides available stock by uniform daily demand. Shortage and horizon replenishment use the positive gap between demand and available stock. Lead-time demand is daily demand times lead days. The existing EOQ solver uses annualized demand and entered ordering and annual holding costs. Working-capital and demand-value estimates require known unit cost or an explicit cost hypothesis and use available stock or modeled demand as labeled.
- **Financial scenarios** compare nominal and discounted collection with the shared dated Present Value model. The shared early-payment model supplies a break-even discount when an alternative moves the same undiscounted invoice amount earlier at the same discount rate. Projected cash flows are explicit assumptions.
- **Comparison** uses one baseline and up to five named alternatives. Users select a metric and direction. Zero denominators leave percentage differences unavailable. Missing assumptions preserve unavailable results. Sales sensitivity holds other assumptions fixed and evaluates up to seven values per axis with the same calculation. Results become stale as soon as an input changes.

## Integration and boundaries

Spring calculates numerical facts for both the workspace and Assistant. The Assistant handles product-based price and contribution thresholds, single-warehouse demand and supplier-cost changes, and ranking by contribution within the Manager's latest saved comparison. The provider receives the existing anonymized numeric context. A forecast baseline keeps the chosen periods, frequency, confidence, quality and target. Confirmed outstanding demand and authorized incoming supply remain separate context. The deterministic extrapolation does not model a newly trained forecast, intraday demand, safety stock or sales lost to insufficient inventory.

The comparison writes no business transactions. Saving persists only a named scenario and its inputs and result in the existing scenario tables. Manager access remains required and the service validates the chosen product and warehouse through the source contracts. Saving recalculates authorized inputs and stores the actual result returned at save time. Reopening uses that immutable snapshot. There is no new migration or dependency.

## Final verification · 18 December 2026

- **Java** passed 34 focused tests with zero failures and zero skips. Included five independent V2 mathematical tests, eight legacy Assistant cases on a separate PostgreSQL database, and the Assistant parser, integration client, forecasting, OR and finance suites. Spring packaging passed. [Regression log](../artifacts/academic-priority/what-if-v2-3a1f034b96/java-regression.log)
- **Python and React** passed 21 focused Python cases and 25 frontend tests. Lint and the production build passed. Vite reported its large-chunk advisory. Python acceptance used Mock AI and controlled provider cases.
- **Reference case** returned EGP 30,000 baseline contribution and EGP 26,000 after changing from 1,000 units at EGP 100 to 1,300 units at EGP 90 with unchanged EGP 70 unit cost. The alternative requires 1,500 units to preserve baseline contribution. Verified break-even, missing costs, zero revenue and negative contribution, comparison direction, forecast demand and stock scope, EOQ, early-payment PV, and two-input sensitivity. [API results](../artifacts/academic-priority/what-if-v2-3a1f034b96/what-if-v2-results.json)
- **Source parity and authorization** matched the legacy wholesale price calculation, the stable and limited Forecasting V2 baselines, and the Assistant's pricing, contribution threshold, demand, supplier-price and saved ranking answers. Anonymous, ordinary Admin and Purchasing accounts were denied. A second Manager could not list, open, run or explain the first Manager's scenarios. An unknown forecast warehouse returned 404. The business-data fingerprint stayed unchanged.
- **Authenticated Chrome** verified the sales comparison, chart, sensitivity grid, stale-result handling, save and reopen, forecast-based scenarios, mobile layout and ordinary Admin restriction. [Desktop sales](../artifacts/academic-priority/what-if-v2-3a1f034b96/desktop-sales-comparison.png) · [Sensitivity](../artifacts/academic-priority/what-if-v2-3a1f034b96/desktop-sensitivity.png) · [Mobile](../artifacts/academic-priority/what-if-v2-3a1f034b96/mobile-sales-comparison.png) · [Forecast scenario](../artifacts/academic-priority/what-if-v2-3a1f034b96/desktop-forecast-scenario.png)

## Remaining limits

- Sensitivity applies to sales and tests bounded grids of one or two inputs. Ranking follows a single selected metric. Multi-objective embedded optimization retains its own milestone.
- Forecast coverage extrapolates the average scenario demand rate when it exceeds the modeled horizon. EOQ assumes steady annualized demand and excludes purchase cost from its annual objective. Scenario revenue on modeled demand assumes the full amount could be served. Forecast-derived finances require recorded or user-supplied costs.
- Scenario operating profit covers only entered costs. Tax, credit losses and business cash flows require separate verified inputs. What-If saves read-only decision support snapshots. Live providers and presentation deployment retain separate approval gates.

## Windows CMD preview

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
python -B verification\academic_priority\what_if_v2_acceptance.py --fresh --preview
```

Open `http://127.0.0.1:15896/login` and use the generated Manager credentials in the printed `preview-login.txt` path. Select **Intelligence → What-if scenarios**. The pointer file is `artifacts/academic-priority/what-if-v2-build.txt`. The preview uses separate Spring 18896, PostgreSQL 55496 and Mock AI 18096 listeners. Ctrl+C stops its own services. To run the acceptance suite use `--fresh --regression` in place of `--fresh --preview`. The documented preview verified login, route access and EGP 26,000 contribution. Both existing Forecasting previews retained their listener PIDs. [Preview verification](../artifacts/academic-priority/what-if-v2-64b77872c4/preview-check.txt)

## Changed files

- `Backend/src/main/java/com/distribumind/modules/planning/application/service/` — `BusinessSimulation.java`, `ForecastService.java`, `ScenarioCalculator.java`, `ScenarioService.java`
- `Backend/src/main/java/com/distribumind/modules/planning/infrastructure/persistence/repository/ScenarioRepository.java`
- `Backend/src/main/java/com/distribumind/modules/planning/presentation/controller/SimulationController.java`, `Backend/src/main/java/com/distribumind/modules/planning/presentation/dto/SimulationDtos.java`
- `Backend/src/main/java/com/distribumind/modules/assistant/` — `AssistantQueries.java`, `AssistantQuestion.java`
- `Backend/src/test/java/com/distribumind/modules/planning/application/service/BusinessSimulationTest.java`, `Backend/src/test/java/com/distribumind/modules/assistant/AssistantPostgresIntegrationTest.java`, `Backend/src/test/java/com/distribumind/shared/integration/DisposablePostgres.java`
- `Frontend/src/features/modules/` — `BusinessSimulationPage.jsx`, `businessSimulation.css`, `ScenariosPage.jsx`
- `verification/academic_priority/what_if_v2_acceptance.py`
- `docs/ENHANCED_WHAT_IF_V2_CHECKPOINT.md`, `DISTRIBUMIND_ACADEMIC_RELEASE_ROADMAP.md`, `DISTRIBUMIND_ACADEMIC_PRIORITY_HANDOVER.md`
