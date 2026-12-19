# Risk & Uncertainty Optimization checkpoint

## Entry gate

18 December 2026. Phase 1 and Phase 2 passed isolated acceptance; prior approvals and evidence remain in their respective checkpoints. Branch feature/academic-priority-features. Work is confined to the priority checkout. The existing Java optimization engine, independent verifier, Phase 1 procurement and Forecast V2 data services are reused. No operational database or paid provider access.

## Stage A-D progress

Implementing bounded joint scenario assumptions, fixed-plan stress testing, reproducible categorical Monte Carlo sampling, minimax robust purchases and two-stage expected-cost recourse with common first-stage lots. Verification pending.

## Recovery checkpoint

18 December 2026, following system restart. GlobalMemoryStatusEx reported 32,540 MiB physical total, 13,755 MiB physical available, 38,684 MiB commit limit, 17,660 MiB available commit. C: 11.9 GiB free, D: 228.5 GiB free; registry reports system-configured paging on C:. No Windows settings were changed. Existing Java, Node, PostgreSQL and browser processes were inspected; no confirmed stale Phase 3 service or conflicting 15902/18902/18102/55502/19902 listener was found. Existing services remain untouched. Earlier failure occurred with only approximately 1,245 MiB available commit despite physical headroom. A low-concurrency, in-process Maven run with an explicit cached Byte Buddy agent succeeded: 5 RiskPlanningTest, 7 ResourcePlanningTest, 7 AdvancedProcurementTest, 8 OptimizationServiceTest, all passing. Retained reports are under `artifacts/academic-priority/ru-build/backend/target/surefire-reports`. The source includes the typed English/Arabic Assistant route from the interrupted turn; it is pending integration verification. Continue UI and ERP wiring before one sequential package and acceptance run. No production JVM settings changed.

## Stage E implementation and pre-smoke verification

Typed Assistant routes reuse the Manager capability, support English/Arabic natural risk requests and compact typed solver scenarios. Integrated Decision Intelligence risk planning, explicit scenario stress presets and joint simulation charts, stockout exposure directly on Products and Inventory, supplier/purchasing context, Phase 1 fixed plan and redistribution handoffs, evaluated forecast demand factors, What-If demand handoff, and Dashboard navigation. The full prior ERP and optimization modules remain in place. The latest six RiskPlanningTest cases and three AssistantQuestionTest cases passed, including exact 108 demand, 30% shortage probability, 12 expected unmet demand, robust lot 140, and stochastic lot 100 with adverse recourse 40 and expected cost 136. Also verified redistribution exposure and invalid inputs. Java package passed. Frontend lint, production build and 30 frontend tests passed (four focused new tests). Verified unused isolated ports 15902/18902/18102/55502/19902. The runner checks physical memory, available commit, OS and workspace disk before services, at every browser stage, during preview and every five seconds during bounded single-JVM native tests. No system settings changed. Smoke and native regression will run sequentially in separate disposable restores to reduce peak memory.

## Mathematical models and provenance

### Fixed plan, exact scenarios and simulation

A bounded single-product plan has opening sellable availability A, common supplier order quantities Q_i, explicit order eligibility and multiples, and 1–8 joint scenarios. Scenario demand D_s, budget B_s, remaining lot storage C_s, horizon H_s, supplier price/transport/capacity/lead time and contribution basis are explicit. On-time receipts are the sum of Q_i whose scenario lead days are within H_s. Unmet demand is max(0, D_s - A - on-time receipts - eligible recourse). Actual modeled spend is sum of Q_i times scenario price plus transport, fixed activated ordering charge, and recourse spend. Budget, supplier capacity, storage and late-arrival flags are calculated separately. The conservative storage limit counts new purchases and recourse even if ordered supply arrives after the horizon. The modeled contribution is served quantity times explicitly supplied benefit before procurement cost, less procurement spend. No unknown shortage penalty, reliability score or safety-stock cost is invented. Stock-only inline review explicitly assumes no purchases or contribution model.

Probability weights are optional for stress and robust planning. If supplied, all scenarios must have nonnegative probabilities summing exactly to one. Expected values and event probabilities are computed by exact weighted sums. Monte Carlo samples the entire joint discrete scenario with a seeded Java pseudo-random generator (100–20,000 draws; one scenario draw contains all uncertain fields). This preserves the user-specified dependence between demand, price, lead time and capacity. Draws are independent conditional on the input distribution. The result includes mean, median, population SD, linear-interpolated 5th/95th percentiles, observed min/max and ten-bin histograms (one bin for a degenerate distribution), plus shortage, budget and capacity-event frequencies. No fitted distribution, calibrated predictive interval or conversion from confidence label to probability is claimed. Java is appropriate for this bounded discrete sampling workload; the accepted Python service remains the canonical forecast provider. No extra numerical libraries are required.

### Robust and stochastic procurement

The shared ojAlgo optimizer constructs integer lot counts x_i and binary activations y_i. The order quantities are Q_i = m_i*x_i and have supplier minimum and maximum bounds with activation links. The upper bound uses the minimum modeled supplier capacity, preserving hard supply across all scenarios. Robust optimization minimizes a single worst-cost epigraph variable z with spend_s <= z for every scenario, hard budget, storage and full on-time demand coverage across all modeled scenarios. The comparator is the user's fixed plan or a deterministic plan optimized on the first scenario using the same constraints. The reported protection cost is the difference in first-scenario modeled spend; baseline scenario violations are explicitly shown. Protection applies only to the finite declared uncertainty set.

Stochastic optimization shares all first-stage lot and activation variables across scenarios (nonanticipativity by construction). Scenario-specific recourse r_s is bounded by explicit emergency procurement capacity and price and is assumed delivered within the modeled horizon. Scenario shortage u_s is bounded by an explicit maximum, and requires a positive penalty if permitted. Each scenario enforces hard budget, lot storage and demand constraint A + on-time receipts + r_s + u_s >= D_s. The objective is sum p_s*(purchase + transport + activation + emergency purchase + penalty*u_s). Budget excludes hypothetical shortage penalty from cash spending. The result returns common initial orders, recourse, unmet demand, actual spend, economic cost, and scenario outcomes; independent recomputation checks scenario feasibility and optimal objective consistency. A feasible incumbent retains its original solver status. The existing shared engine independently verifies integrality, numerical bounds, objective and constraint rows. Bounded model sizes and solver deadlines are inherited from the accepted optimizer; maximum eight suppliers and eight scenarios. No separate stochastic solver or LLM solver is introduced.

### Redistribution and contextual uncertainty

A fixed Phase 1 warehouse transfer result is tested against alternate demand and route capacity/transport-cost multipliers. The existing Phase 1 redistribution service validates the base problem; its transfer quantities are retained. Original lane capacity, source buffer and destination deficit, and no transfer chains are enforced. Adverse outcomes report remaining shortage, costs, source-buffer and route-capacity breaches. A breached fixed plan is an exposure finding and provides no new transfer execution authority. The purchase and risk workspace share source assumptions and can carry single-product optimized quantities, original offer and cost assumptions without relabeling them as transactions.

### ERP, Forecasting and AI integration

Manager-only endpoints and workspace use the existing authorization policy. Product/site context comes from Phase 1's authorized availability and supplier evidence, and is re-read on the server before an ERP-linked calculation. Actual unit/domain are checked and scenario demand is conservatively raised to include recorded unreserved commitments when larger. Available stock is distinct from reserved, held, in-transit, proposed purchases and future receipts. Forecast-linked stress/simulation calls the accepted forecast service using current single-site history and evaluated confidence, applies explicit demand factors, preserves source/target/horizon/model/evaluation/coverage/limitations and suppresses recommendations for limited or stale forecasts. No reliability is inferred. These modes use the authorized availability and confirmed unreserved demand; genuine forecast distributions remain unavailable.

Products and Inventory include an inline stockout exposure recommendation with entered demands and optional probabilities. Purchase Orders and Suppliers expose risk-aware planning and the Phase 1 single-product purchase result carries a hypothetical fixed order with its entered supplier terms. Forecasting links to contextual forecast risk, What-If carries inventory demand alternatives with baseline available stock held fixed and requires horizon confirmation, and Dashboard provides a relevant shortcut alongside existing bounded attention indicators. No optimization runs automatically on page load. The shared risk workspace provides business input controls, scenario/transfer results, actual returned histogram and comparison visuals, feasible/infeasible status, stale-request cancellation, and optional typed Advanced Optimization controls. No new navigation page per mathematical method.

The existing bilingual Assistant handles natural risk requests (specific missing assumptions and authorized product evidence), compact typed `solve risk stress/simulate/robust/stochastic {JSON}`, and local grounding under Mock provider outage. The LLM receives only the existing filtered numerical context; no unrestricted SQL, transactions or arbitrary solver expressions. Larger scenarios follow the existing 1,000-character Assistant message bound and use the workspace. Access does not grant purchase approval or stock movement rights.

### Bounds and remaining limitations

Single product, single planning horizon, finite joint categorical scenarios and explicit recourse. The model does not implement multi-stage rolling inventory dynamics, a fitted continuous distribution, calibrated residual intervals, general stochastic routing or payment/collection timing risk. Existing deterministic TVM/What-If finance remains available. Actual current supplier prices, arrival schedule, reliability, labor/transport capacity and opportunity contribution require verified values or explicitly entered assumptions. Transfer stress uses a fixed redistribution plan and checks exposure, rather than reoptimizing operational custody. No new risk model automatically executes purchase, receiving, transfer, dispatch, approval or accounting. Forecasted issues remain a demand proxy. The existing specialized Manager scope protects risk planning; authorized Purchasing retains its accepted Phase 1 replenishment workflow.

## Exact changed files

- `Backend/src/main/java/com/distribumind/modules/optimization/RiskPlanningModels.java`, `RiskPlanningService.java`, `RiskPlanningController.java`
- `Backend/src/main/java/com/distribumind/modules/assistant/AssistantQuestion.java`, `AssistantQueries.java`, `AssistantDecisionSupport.java`
- `Backend/src/test/java/com/distribumind/modules/optimization/RiskPlanningTest.java`, `Backend/src/test/java/com/distribumind/shared/integration/DisposablePostgres.java`
- `Frontend/src/features/optimization/RiskPlanningPage.jsx`, `riskPlanning.css`, `riskInputs.js`, `riskInputs.test.js`, `StockRiskRecommendation.jsx`, `OptimizationPage.jsx`, `AdvancedProcurementPage.jsx`
- `Frontend/src/features/modules/StockHealthPage.jsx`, `InventoryPage.jsx`, `ModulePage.jsx`, `DemandForecastingDevelopment.jsx`, `BusinessSimulationPage.jsx`
- `Frontend/src/features/dashboard/Dashboard.jsx`, `Frontend/src/features/assistant/AssistantPage.jsx`
- `verification/academic_priority/risk_uncertainty_acceptance.py`, `or_workspace.py` (opt-in preview memory monitoring only)
- `docs/RISK_UNCERTAINTY_OPTIMIZATION_CHECKPOINT.md`, roadmap and persistent handover (final updates after acceptance).

## Stage F progress

Final isolated backend JAR built; final frontend lint, production build and 30/30 frontend tests passed. Initial Java Stage A-D tests 27/27; current 6 risk tests and 3 Assistant parser tests passed. Frontend report `artifacts/academic-priority/ru-build/frontend-tests.log`. Final API/Chrome smoke run is in progress at `artifacts/academic-priority/ruv3-b233fd110d`. Preflight available RAM 13,564 MiB and available commit 15,862 MiB. All verification temporary services are scoped to guarded fresh alternate-port copies; the harness stops its own application processes before native regression and stops its own database on completion. No acceptance claimed yet.

The first full authenticated smoke run `ruv3-b233fd110d` passed all API and Chrome assertions, including seeded simulation parity, robust and stochastic reference outcomes, validated ERP/forecast source, limited confidence suppression, bilingual Assistant grounding, transfer exposure, What-If handoff, provider outage/local fallback and unchanged ERP business-record fingerprint. No Phase 3 listener remained afterward. Resource log recorded minimum available commit 14,360 MiB. Screenshot review found clear responsive rendering; refined histogram lower/upper labels, mode switching retains the input scenario, and the embedded review link carries calculated stock-only inputs into the risk workspace. The final frontend lint/30 tests/build passed. Added independently calculated supplier-switch and nonzero budget/capacity probability tests to the existing Java regression source. The packaged backend is unchanged by these final UI and test-only refinements. Rerunning final smoke for the updated frontend, then guarded native regression separately.

Final UI/API smoke `ruv3-165166fe3d` completed successfully, including scenario retention, authenticated desktop and 390px Chrome, product stockout and redistribution, supplier/What-If context, exact and probabilistic risk, bilingual typed Assistant, current forecast parity and local provider-outage fallback. All guarded API, Chrome and DB services shut down. Available commit stayed above 14,000 MiB during the final smoke. The final Java source is unchanged from the packaged backend; two additional focused risk tests are present in the isolated regression copy. Native regression will now run alone on a separate guarded archive restore, with its temporary application services stopped before the single JVM begins.

## Final acceptance recovery

The usage-limit interruption left the full native regression `ruv3-1612283a84` completed successfully. All 11 test reports total 57 Java tests, zero failures, errors or skips, including eight RiskPlanningTest cases, seven ResourcePlanningTest, seven AdvancedProcurementTest, eight OptimizationServiceTest, eight Assistant integration, three Assistant parser, two Forecasting, three Management Forecast, five Business Simulation, five Financial and one Sales workflow regression. The source and isolated test copies match byte-for-byte for all Phase 3 Java files. [Final Java regression](../artifacts/academic-priority/ruv3-1612283a84/java-regression.log). [Native resource monitor](../artifacts/academic-priority/ruv3-1612283a84/resource-monitor.log).

The latest UI refinement adds forecast evidence (target, model, site, fitted history, horizon, observed/missing days and evaluation metrics) and marks a carried forecast as hypothetical demand when changing to a purchase optimization mode. The final frontend lint, 30/30 tests and production build passed on the current source. [Frontend tests](../artifacts/academic-priority/ru-build/frontend-tests.log), [production build](../artifacts/academic-priority/ru-build/frontend-build.log). Python controlled contract suite 26/26 passed. [Python tests](../artifacts/academic-priority/ru-build/python-tests.log). The Vite large-chunk advisory remains. Preview startup and the latest forecast UI refinement are being checked in `ruv3-6e34946cbf`. Recovery preflight showed 16,237 MiB available physical RAM, 15,215 MiB available commit, 8,268 MiB free on C: and 233,497 MiB on D:. No Phase 3 listener was present. No production JVM or Windows configuration changed.

## Verified reference cases and screenshots

| Reference | Actual verified outcome |
|---|---|
| Exact demand (0.20 × 80, 0.50 × 100, 0.30 × 140) | Expected demand 108, shortage probability 30%, expected unmet 12 and worst unmet 40 at 100 available |
| Seeded Monte Carlo, 10,000 draws, seed 42 | Exact case reproduced; simulated shortage 30.03%, mean demand 108.118 (API scenario ordering), mean unmet 12.012; median 100, P05 80, P95 140 |
| Robust minimax | 140 shared units, worst cost EGP 140, full coverage; API first scenario baseline 80 units and protection cost EGP 60. UI base scenario 100 units gives protection cost EGP 40. |
| Robust supplier decision | Price shock shifts order from A to B, 100 units at worst EGP 200 vs baseline EGP 100 |
| Two-stage stochastic | 100 common first-stage units, adverse recourse 40, expected economic cost EGP 136, zero unmet |
| Budget and capacity exposure | Explicit 30% adverse scenario produces exact excess budget probability 30%, capacity excess probability 30%, expected cost EGP 130 and expected unmet 30 |
| Warehouse redistribution | Fixed 40-unit transfer, base shortage 30, adverse shortage 60, modeled cost EGP 100, source buffer and lane capacity violations flagged |
| Authorized stockout | 893 EA available, adverse demand 1,000, worst shortage 107, expected unmet 32.1, conditional shortage probability 30% |
| Evaluated forecast | 295.714286 predicted issues at 30 days; explicit factors 0.8/1/1.2 produce 236.571429/295.714286/354.857143 effective demand. Sparse forecast suppresses advice. |
| Assistant | Canonical English/Arabic exact metrics 108 demand, 12 unmet and 30% probability; local fallback 108 demand when Mock AI unavailable |

[Final API results and fallback evidence](../artifacts/academic-priority/ruv3-165166fe3d/risk-results.json). [Smoke resource monitor](../artifacts/academic-priority/ruv3-165166fe3d/resource-monitor.log). Manager authorized, ordinary Admin and Purchasing denied, unavailable warehouse denied, current ERP stock and forecast revalidated, and the isolated ERP fingerprint remained identical. Histogram intervals and zero counts are readable; the authenticated browser verified input retention during risk mode switching.

| Screen | Genuine Chrome evidence |
|---|---|
| Exact scenario stress | [Stress assessment](../artifacts/academic-priority/ruv3-165166fe3d/risk-stress.png) |
| Monte Carlo | [Simulation and histograms](../artifacts/academic-priority/ruv3-165166fe3d/risk-simulate.png) |
| Conservative procurement | [Robust plan](../artifacts/academic-priority/ruv3-165166fe3d/risk-robust.png) |
| Expected-cost procurement | [Stochastic plan](../artifacts/academic-priority/ruv3-165166fe3d/risk-stochastic.png) |
| Embedded stockout | [Product recommendation](../artifacts/academic-priority/ruv3-165166fe3d/risk-product-context.png) |
| Transfer risk | [Warehouse redistribution](../artifacts/academic-priority/ruv3-165166fe3d/risk-redistribution.png) |
| What-If demand handoff | [Scenario context](../artifacts/academic-priority/ruv3-165166fe3d/risk-what-if.png) |
| Assistant | [Grounded risk answer](../artifacts/academic-priority/ruv3-165166fe3d/risk-assistant.png) |
| Mobile | [390px Chrome](../artifacts/academic-priority/ruv3-165166fe3d/risk-mobile.png) |

## Windows CMD preview

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
python -B verification\academic_priority\risk_uncertainty_acceptance.py --fresh --preview
```

Open `http://127.0.0.1:15902/login`. Use the disposable Manager email/password in the printed `preview-login.txt` file. The separate printed `purchase-preview-login.txt` is for the existing Purchasing workflows; specialized risk planning requires Manager. Open Decision Intelligence > Risk-aware business planning, choose a mode, Load synthetic reference and Calculate risk assessment. The launcher restores the verified archive into disposable ports 15902 UI, 18902 Java, 18102 Mock AI and 55502 PostgreSQL, with 19902 for Chrome acceptance. Ctrl+C stops its own services. The build pointer is `artifacts/academic-priority/ru-build.txt`.

This isolated preview uses the established guarded password-login configuration (`MOCK_OTP=False`), as previous academic advanced-decision preview runners did. Those temporary fixture accounts authenticate via the existing password login endpoint. Mock OTP authentication remains part of the existing Phase E workflow and its own preview. Phase 3 does not modify authentication policies, login implementation, OTP security, credentials outside the isolated database or role assignments in operational data.

## Final gate - 18 December 2026

**PASS - isolated Risk & Uncertainty Optimization acceptance.** The final backend source and focused tests match the isolated build, the separate native regression completed, the current frontend build and test suites passed, and authenticated preview verified the latest forecast evidence, provenance handoff and Arabic scenario results. [Preview check](../artifacts/academic-priority/ruv3-6e34946cbf/preview-check.txt), [forecast evidence](../artifacts/academic-priority/ruv3-6e34946cbf/risk-forecast-evidence.png), [forecast handoff](../artifacts/academic-priority/ruv3-6e34946cbf/risk-forecast-handoff.png), [Arabic Assistant](../artifacts/academic-priority/ruv3-6e34946cbf/risk-assistant-arabic.png), [preview resource monitor](../artifacts/academic-priority/ruv3-6e34946cbf/resource-monitor.log). Final test totals: 57 Java, 26 Python and 30 frontend, all passed. Final frontend lint and production build and Java package passed. No Phase 3 verification listener remains. Original ERP data and academic archive, paused Phase D, backups and recordings preserved. No migration, paid service, new dependency or authentication-policy change. Deferred capabilities and limitations are documented above. Await owner review before a subsequent milestone.
