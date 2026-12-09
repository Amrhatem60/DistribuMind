# DistribuMind full business audit

Audit date 2026-12-08. Scope is read-only review and Phase 3 planning. Findings apply to the pinned source tree below.

## Repository baseline

- HEAD is `adc9b100c94dbd587fee283f761ed7d944262caf` on `appmod/java-upgrade-precheck-fallback`. Cached `origin/main` is `450115a827ddeb3da3ae1236fa6c33128439fd1a`. Both resolve to tree `f589a24273fc69c0df62282c01f8266b379c07b7`. The local main branch is separate at `0732674`. Initial Git status was clean. A read-only GitHub lookup using Windows certificate verification confirmed live main at the same SHA. The merge commit subject identifies PR #8, and its second parent is HEAD.
- Phase 2.1 reports 36 Maven, 40 Python and six Node passes, six API/browser groups and populated V23 to V28 verification. These are historical evidence. The 19.50/22 score describes prior acceptance criteria only. This audit has made no runtime calls.

## Persistent checkpoint

| Package | Status | Saved evidence / continuation |
|---|---|---|
| W0 Baseline and discovery | Completed | Pinned current and live remote Git trees, policy, handover, PDF text and diagrams, migrations and module map saved. |
| W1 Research | Completed for desk research | S01–S15 and additional research indexed. Applicability and field validation remain open. |
| W2 Foundation and commercial audit | Completed statically | M01–M10 and 45 rule rows. Historical acceptance and later runtime gates identified. |
| W3 Logistics, intelligence and UX audit | Completed statically | M11–M16 and 14 rule rows. Browser and provider evidence remains historical. |
| W4 Phase 3 design and acceptance | Completed for planning | P3-01–P3-11 and T01–T12 delivered. D01–D08 and OD02–OD04 pending owner decisions. |
| W5 Closeout | Completed for planning | Exact rules, links, report formats, arithmetic fixtures, harness syntax and document-only Git scope verified. Open runtime and live provider checks carry forward. |

Resume at the first partial package. Compare the pinned Git tree and read the saved evidence rows before opening source again. Completed package status describes audit coverage, while rule status describes application behavior. Keep runtime verification separate from static evidence.

## Shared evidence index

| ID | Evidence and scope |
|---|---|
| E01 | [Owner policy](DISTRIBUMIND_BUSINESS_RULES_AND_POLICIES.md), complete BR catalogue, D01–D08 and A01–A14. |
| E02 | [Phase 2.1 handover](DISTRIBUMIND_PHASE2_1_HANDOVER.md), [progress](DISTRIBUMIND_PHASE2_1_PROGRESS.md), [test matrix](DISTRIBUMIND_PHASE2_1_TEST_MATRIX.md), [verification](verification/phase21/README.md). Historical unless independently reproduced. |
| E03 | [Owner decisions](DISTRIBUMIND_REQUIRED_DECISIONS.md). MVP billing on posted fulfilment, EGP, warehouse-weighted costing and kilograms-only delivery capacity are baseline decisions. Revised control-transfer and capacity policy needs explicit transition approval. |
| E04 | [Documentation map](README.md). Original draft and pending approval notes provide context. E01 is the owner-approved audit target. |

| E05 | [Original PRD/SRS and ERDs](<docs/DistribuMind - Final Project Documentation (2).pdf.pdf>) (physical pages 10–18, 19–25, 29–48), [schema delta](<docs/DistribuMind_Schema_Delta_v1.1.pdf.pdf>), [implemented ERD through V12](docs/PROJECT_CONTEXT.md/database/erd/distribumind-implemented-v1-v12.mmd), [API](docs/PROJECT_CONTEXT.md/api/rest-api-catalogue.md), [RBAC](docs/PROJECT_CONTEXT.md/specs/03-rbac-matrix.md). The PDF's architecture and logical schema contain proposals. The live model must be traced from the V1–V28 sequence. |
| E06 | [Backend modules](Backend/src/main/java/com/distribumind/modules), [migrations](Backend/src/main/resources/db/migration), [tests](Backend/src/test/java/com/distribumind), [frontend features](Frontend/src/features), [browser and fixtures](verification/phase21), [FastAPI contract and tests](AI-Service). |

### Foundation and commerce evidence

Paths below are relative to E06's Backend module root unless otherwise linked. Endpoints omit the shared `/api/v1` prefix. Test names identify available evidence, including cases previously run in E02.

| ID | Module and implementation evidence | Findings and verification boundary |
|---|---|---|
| M01 | Identity/RBAC. `auth/application/service` and `auth/infrastructure/security`; V10/V13/V26/V27; browser [session handler](Frontend/src/services/auth.js) | Refresh rotation, deactivation and rate control present. `JwtAuthenticationFilterTest`, `UserManagementServiceTest`, `AuthServiceTest` and Phase 2.1 identity group cover selected cases. Browser uses sessionStorage for tokens. Production trust boundary, retention and exhaustive combined-role testing open. |
| M02 | Units, category, product. `catalog/presentation/controller/CatalogController.java`, `CatalogService`, V1/V9, ModulePage | SKU and base unit exist, mutations Admin/Manager. Decimal restrictions and master lifecycle have partial support. No historical UOM conversion model. `CatalogServiceTest` covers duplicate unit code and E02 master data paths are representative. |
| M03 | Supplier and purchasing. `suppliers`, `procurement/application/service/PurchaseOrderService.java`, `PurchaseOrderController`; V2/V3/V14; ModulePage and ProcurementDialog | Active supplier/product checks; Purchasing drafts/submits, Manager approves; no requisition or supplier liability/payment chain. Manager cancel closes the partially received remainder. There is no explicit close action for fully received POs. Partial cancellation and requester/approver controls require acceptance. |
| M04 | Receiving. `procurement/application/service/receiving/GoodsReceiptService.java:41`; `/goods-receipts/{id}/post`; V4/V14; ProcurementDialog | Receipt and PO locked before rechecking physical remaining; accepted lines alone create sellable stock. 80 accepted of 100 physically received can set PO RECEIVED. Policy must define rejected replacement/closure. No receipt-specific compensating flow or supplier return. `GoodsReceiptConcurrencyIntegrationTest` covers concurrent posts and accepted quantity. |
| M05 | Warehouses/inventory. `warehouses/domain/model/Warehouse.java`, `WarehouseController`, `inventory/application/service/InventoryService.java:555`, `InventoryController`; V5/V6/V11/V12; InventoryPage | Product × warehouse balance and reservation, transactional ledger, scoped filters supplied by caller, adjustment audit. No manager/staff assignment or stock status pools. Global roles govern operations. Adjust generates a fresh reference per call and lacks linked approval. `InventoryPostgresIntegrationTest` covers reservations and receipts. |
| M06 | Transfer. `inventory/application/service/transfer/StockTransferService.java:177`, `StockTransferController`; V7/V15; InventoryPage | Draft→transit→posted path uses locks; full receipt only. Live legacy `POST /inventory/transfers/{id}/post` applies a direct source/destination move. No staged source reservation, verified destination quantities or discrepancy state. Staged transfer test rejects retries, while a separate test explicitly preserves previous destination average when transferring costed stock. |
| M07 | CRM/pricing. `customers/application/service/CustomerService.java`, `pricing/application/service/PricingService.java`; V11/V16; ModulePage, PricingPage | Customer ownership, protected credit settings, customer-before-general price and qualifying tier. EGP draft price and source snapshot; unchanged draft price inputs reuse the draft price. Tax basis and designated revision policy require owner review. `CustomerServiceTest` and `PricingPostgresIntegrationTest` cover scope and overlaps. |
| M08 | Sales and fulfilment. `sales/application/service/SalesOrderService.java:103`, `SalesOrderReservationService`, `FulfilmentService`; V11/V12/V16–V18; SalesOrdersPage | One selected warehouse, customer lock, stock reservation when enabled, customer scope, partial issue and replay. Availability-only setting can confirm without durable reservation. No separate pick/pack, short-pick or alternative ATP engine. Existing Postgres integration covers partial issue. |
| M09 | Credit, invoices and payments. `finance/application/service/CreditExposureService.java:31`, `BillingService.java:67`, `:122`; V11/V18/V22; BillingPage | Issued AR plus net uninvoiced commitments, coded same-customer allocation with sorted invoice locks and replay. Invoice can be issued on fulfilment under MVP terms. Full payment allocation mandatory, audited void allowed for eligible invoices. Manager can enter discount/credit reason on confirmation without a separate request. Historical as-of reconciliation and broader concurrency open. `CreditExposurePostgresIntegrationTest` and E02 commerce path. |
| M10 | Customer returns. `returns/application/service/ReturnService.java:87`, `:134`, `:152`; V20/V22; ReturnsPage | Locks original issued invoice, caps quantities, uses original net price with cumulative rounding, credits before final restock, restocks captured-cost items only if RESTOCKABLE. DAMAGED lacks positive quarantine custody, and fulfilment/invoice eligibility lacks delivery proof. E02 covers credit and one-time restock. |

## Approved rule traceability

The seven policy status labels apply to observed application behavior. A missing capability in a bounded source/schema/UI review is recorded as NOT IMPLEMENTED. A present subset is PARTIALLY IMPLEMENTED. CONFLICTING IMPLEMENTATION flags competing active paths or approved baseline directions. Acceptance tests below are prospective unless named as historical evidence above. API, UI, persistence, authorization and historical test pointers are inherited from the referenced module evidence.

| Rule | Status | Evidence, business problem, acceptance and phase |
|---|---|---|
| BR-WH-001 | NOT IMPLEMENTED | M05, ownership. Activate with one primary manager and preserve legacy history; 3.1 with 3.0 scope prerequisite. |
| BR-WH-002 | NOT IMPLEMENTED | M05/M04/M06/M08, record isolation. Verify list/detail/commands/reports/AI deny peer and unassigned warehouses; 3.0–3.1. |
| BR-WH-003 | NOT IMPLEMENTED | M05, queue ownership. Release routes to assigned manager and only eligible assignees can claim, with history; 3.1. |
| BR-WH-004 | NOT IMPLEMENTED | M01/M05, coverage. Bounded delegate expires/revokes and cannot widen scope; 3.1. |
| BR-SEC-001 | PARTIALLY IMPLEMENTED | M01 and M11, coordinator split present. Compare role grants and full permission matrix across migration, including combined roles; 3.0. |
| BR-SEC-002 | INCORRECTLY IMPLEMENTED | M08/M09, approval independence. Manager confirmation accepts own override reason; require distinct approver/escalation across sensitive actions; 3.0. |
| BR-MD-001 | PARTIALLY IMPLEMENTED | M02, normalized quantities. Stable SKU and base UOM exist. Convert 2 cartons × 24 to 48 with frozen mapping and reject incompatible dimensions; 3.0/3.3. |
| BR-MD-002 | PARTIALLY IMPLEMENTED | M02/M03/M05/M07, historical referential integrity. Status changes and selective active checks exist; verify all new commands reject inactive references while histories and authorized corrections still read; 3.0. |
| BR-INV-001 | PARTIALLY IMPLEMENTED | M05/M08, overselling. V12 constraints and concurrency test for active reservation. Validate sellable categories and two 80-unit attempts against 100 including reservation-setting behavior; 3.0. |
| BR-INV-002 | PARTIALLY IMPLEMENTED | M05, traceable immutable correction. Reason audit exists; require linked operation key, replay and no update/delete by application principal; 3.0. |
| BR-INV-003 | CONFLICTING IMPLEMENTATION | M05/M06/M10, warehouse value. Receipts average per warehouse, transfer test preserves nonempty destination pool despite known inbound cost. Transfer and return reconcile total captured value or report unknown; 3.0, D01. |
| BR-INV-004 | NOT IMPLEMENTED | M04/M05, receipt errors vs physical returns. Original receipt and linked compensating entry reconcile quantity/value, dependent issue routes to Finance; 3.0, D01. |
| BR-INV-005 | CONFLICTING IMPLEMENTATION | M06, chain of custody. Legacy one-step endpoint competes with staged path. Reserve, ship 40, accept 38 and reconcile 2 with separate authorities; 3.0–3.1. |
| BR-INV-006 | NOT IMPLEMENTED | M05, count vs posting. Count produces observed/expected/variance and separate authorization before balance change; 3.0. |
| BR-INV-007 | NOT IMPLEMENTED | M05, expired stock. Require lots where configured, choose earliest eligible expiry and reject expired; 3.3. |
| BR-INV-008 | PARTIALLY IMPLEMENTED | M05/M12, unknown cost carried, no acquisition/write-down workflow. Confirm approved adjustment basis plus incomplete-cost metrics; 3.3. |
| BR-PO-001 | PARTIALLY IMPLEMENTED | M03/M04, approved purchasing. Exercise draft→closed, partial and manager cancellation of approved remainder; reject draft receipts; 3.0. |
| BR-PO-002 | PARTIALLY IMPLEMENTED | M04, inspection and tolerance. Verify physical 100/accepted 80/rejected 20, replacement/closure policy and approved tolerance; 3.0. |
| BR-PO-003 | NOT IMPLEMENTED | M04, order remainder and vendor reconciliation. Correct posted 20 of 100 and show net acceptance 80 or explicit closed exception; 3.0. |
| BR-PO-004 | PARTIALLY IMPLEMENTED | M13, low stock/reorder proxy. Inventory position counts each confirmed inbound/commitment once; ROP fixture 450, advisory only; 3.3. |
| BR-PO-005 | NOT IMPLEMENTED | M03/M12, reliability vs spend. Scorecard reports lead time/on-time/accepted/cost with sample counts, unknown empty sample; 3.3. |
| BR-PO-006 | NOT IMPLEMENTED | M13, order sizing. EOQ supplied only with compatible positive inputs and data sufficiency; 3.3 optional. |
| BR-SO-001 | PARTIALLY IMPLEMENTED | M07–M09, independent commerce states. Confirm only valid customer, price, credit and supply; billing/delivery remain independent, explicit reservation policy; 3.0. |
| BR-ALLOC-001 | NOT IMPLEMENTED | M08, service vs sourcing cost. Compare fully feasible single/split/transfer alternatives with stable tie-break; 3.2. |
| BR-ALLOC-002 | NOT IMPLEMENTED | M05/M08, future supply commitments. Dated inbound cap survives concurrent promise while physical stock stays unchanged; 3.2. |
| BR-ALLOC-003 | NOT IMPLEMENTED | M08, customer consent. Persist agreement for split/substitution/backorder and reject stale reservation atomically; 3.2. |
| BR-FUL-001 | PARTIALLY IMPLEMENTED | M08, warehouse execution. Pick and pack independent of issue and track line-level partials; 3.0. |
| BR-FUL-002 | NOT IMPLEMENTED | M08, stock discrepancy. Pick 450/500 and hold/reallocate 50 without adjusting physical stock; 3.0. |
| BR-FUL-003 | PARTIALLY IMPLEMENTED | M08/M11, issue and custody. Replay issue, release pre-dispatch cancellation, reconcile post-dispatch recovery; 3.0. |
| BR-FUL-004 | CONFLICTING IMPLEMENTATION | M09/E03, control transfer and COGS. Demo invoices from stock fulfilment; use owner-approved trigger and test failure without premature revenue or automatic cancellation; 3.0. |
| BR-PRICE-001 | PARTIALLY IMPLEMENTED | M07/M08, contractual price. Tier/price and discount snapshot work in EGP, proposed currency/tax basis pending; test price-list revision leaves invoice historical line unchanged; 3.0. |
| BR-PRICE-002 | PARTIALLY IMPLEMENTED | M08/M12, margin discipline. Discount cap audited; no automatic approval on unknown captured cost or below-margin order; 3.4. |
| BR-CR-001 | PARTIALLY IMPLEMENTED | M09, exposure continuity. Invoice transition preserves exposure; concurrent confirmation and material changes reconcile under customer lock, including void/credit interactions; 3.0. |
| BR-CR-002 | PARTIALLY IMPLEMENTED | M09, bounded credit. Order-specific audit exists; test amount, expiry, separation and replay; 3.0. |
| BR-FIN-001 | CONFLICTING IMPLEMENTATION | M09/E03, AR integrity. Existing exact full allocation and void semantics conflict with explicit unallocated cash/linked corrections direction. Owner must approve migration of behavior; test replay and invoice 1000 less 600 less 100 = 300; 3.0. |
| BR-FIN-002 | PARTIALLY IMPLEMENTED | M09/M12, aging. Current bucket report exists; add as-of including credits, posted allocations and historically visible invoice states; 3.4. |
| BR-FIN-003 | NOT IMPLEMENTED | M09/M14, time value. ACT/365F, signed dated flows and independent rounding fixture; 3.4. |
| BR-FIN-004 | NOT IMPLEMENTED | M09/M14, purchasing power. Test equivalent nominal and real discounting with documented rates, no duplicate risks; 3.4. |
| BR-FIN-005 | NOT IMPLEMENTED | M09/M14, early settlement. Compare 98000 today with delayed PV under coherent assumptions; 3.4. |
| BR-FIN-006 | NOT IMPLEMENTED | M09/M14, liquidity gap. Missing opening liquidity/AP yields incomplete flows and separate committed/forecast estimates; 3.4. |
| BR-FIN-007 | PARTIALLY IMPLEMENTED | M12, profitability. Captured cost and some delivery spend present; customer/product attribution, cost coverage and contribution margins need reconciliation; 3.4. |
| BR-FIN-008 | NOT IMPLEMENTED | M09/M14, credit risk. Advisory payment behavior with sample limits and insufficient-history status; 3.4. |
| BR-FIN-009 | NOT IMPLEMENTED | M12/M14, working capital. Turnover endpoint returns UNDEFINED, and DSO/DPO/CCC and validated break-even are absent. Missing denominators remain unavailable; 3.4 optional. |
| BR-RET-001 | PARTIALLY IMPLEMENTED | M10, return eligibility and condition. Require delivered quantity and quarantine custody; prove partial damage and replay; 3.0. |
| BR-RET-002 | PARTIALLY IMPLEMENTED | M10, original value. Original invoice value/cost captured; refund/tax/credit and incomplete cost need explicit policy; 3.0/3.4. |

### Package checkpoint update

W2 foundation and commercial source trace is saved through BR-RET-002 (45 rows). Runtime verification remains historical. The last open findings in this package concern receipt remainder, transfer carrying value, fulfilment control transfer, unallocated cash and requester/approver scope. W3 records the logistics, planning, KPI and AI rows below.

### Logistics, analytics and supporting modules

| ID | Module evidence | Findings and verification boundary |
|---|---|---|
| M11 | Fleet and delivery, `delivery/application/service/DeliveryPlanService.java:73`, `:109`, `:136`; `DeliveryPlanController`, `VehicleController`, V11/V19/V26, [DeliveryPlansPage](Frontend/src/features/modules/DeliveryPlansPage.jsx) | Explicit coordinator planning/fleet roles. Pure driver assigned SQL list/detail and stop outcomes; mutation checks assigned actor. Scheduler serializes plan commands and blocks same vehicle/date, lacks driver/maintenance intervals. Capacity in kg; product weight read at dispatch. Fully fulfilled orders only, no partial shipment plan. Failed stop is terminal and plan can close once every stop has an outcome. Cost optional, schematic manual route. E02 exercised role isolation/failed/completed paths, not recovery or fleet collisions. |
| M12 | Reports and dashboards, `analytics/application/service/{DashboardService,WorkspaceAnalytics,InventoryAnalyticsService,ProfitabilityService}.java`, `/analytics/workspace`, `/analytics/profitability`; V17/V18/V22, [definitions](DISTRIBUMIND_ANALYTICS_METRICS.md), Dashboard/AnalyticsCharts/ProfitabilityPage | Current snapshots and selected periods coexist. Aging uses current date/current credits, payment allocation history capped and privileged, sales rankings prior to credits, delivery activity mixes plan date and stop timestamps across metrics. Cost may be incomplete. Period/error/empty behavior historical browser-tested. See requirements KPI register for canonical replacements. |
| M13 | Reorder and demand, `planning/application/service/PlanningService.java:22`, `:73`, `PlanningController`, V8/V23, `/inventory/{reorder-levels,alerts/low-stock,demand-plan,demand-plan/insights}`, InventoryPage and dashboard | Active replenishment configuration and issue-out demand proxy plus invoiced comparison. Warehouse ID is a filter; requests are governed by global roles. No demand censored-history or chronological model selection. Demand AI inputs bounded in E02, no verified forecast accuracy. |
| M14 | What-If, `planning/application/service/{ScenarioCalculator,ScenarioService}.java`, V11/V21/V28, `/scenarios/{id}/run`, `/scenarios/{id}/explain`, ScenariosPage | Six deterministic models with saved baseline and versioned assumptions/results. Run returns existing calculated result; explain updates the explanation fields separately. Standalone scenario list/detail/run/explain are Manager-wide, while latest scenario supplied to Assistant is creator-scoped. New run identity should preserve existing results. E02 ran six models and mock failure/recovery. Reference [current formulas](docs/PROJECT_CONTEXT.md/decision-intelligence/what-if-and-ai.md). |
| M15 | Assistant and FastAPI, `assistant/AssistantService.java:138`, `:225`, `AssistantQuota`, `/assistant/conversations`, V24/V25/V28, [AssistantPage](Frontend/src/features/assistant/AssistantPage.jsx), [AI contract](AI-Service/API_CONTRACT.md) | Admin/Manager only; owner-specific history, versioned attempt lease and durable usage events, provider outside short claim/finalization transactions. Latest owned scenario and bounded subject-based metrics, global context absent warehouse assignment. FastAPI token check, bounded schemas, mock/provider labeling; narrative remains untrusted. `AssistantPostgresIntegrationTest`, `AiServiceClientTest`, six FastAPI test files and E02 mock browser case. |
| M16 | Notifications, audit, workspace shell and system configuration, `notifications`, `audit`, [shell](Frontend/src/app/Shell.jsx), V10/V11, [verification](verification/phase21) | Account-scoped notices and role-restricted audit are separate from warehouse work ownership. Cross-domain approvals require immutable reason/scope events. Responsive navigation, accessible labels and shared async feedback are visible in source and representative browser evidence. Full keyboard/focus, contrast, screen reader, operational exception and multi-role UI remain open. |

| Rule | Status | Evidence, business problem, acceptance and phase |
|---|---|---|
| BR-LOG-001 | PARTIALLY IMPLEMENTED | M11, double booking. Same vehicle/date guarded. Two overlapping vehicle or driver bookings reject one, maintenance interval blocks; 3.0. |
| BR-LOG-002 | PARTIALLY IMPLEMENTED | M11, overload. Kg checks and default-disabled override exist. Volume, compatible units and controlled missing measurement evidence gate dispatch; 3.0. |
| BR-LOG-003 | PARTIALLY IMPLEMENTED | M11, failed attempt recovery. Outcome recorded once; retain failed attempt when creating retry/reschedule or return; 3.0. |
| BR-LOG-004 | PARTIALLY IMPLEMENTED | M10/M11, goods custody. Failure does not itself restock; failed cargo and verified returned acceptance need distinct movements, no automatic invoice reversal; 3.0. |
| BR-LOG-005 | NOT IMPLEMENTED | M11, route feasibility. Missing verified matrix gives schematic/manual, report unassigned stops and solver termination; 3.5. |
| BR-LOG-006 | PARTIALLY IMPLEMENTED | M11/M12, fleet economics. Time and optional trip costs exist. Availability intervals, distance, missing-history handling and cost attributed to failed attempts required; 3.5. |
| BR-PLAN-001 | PARTIALLY IMPLEMENTED | M13, censored demand. Movement and invoice proxies exist. Unknown/censored weeks flagged separately from genuine zeros; 3.6. |
| BR-PLAN-002 | NOT IMPLEMENTED | M13, forecast validation. Chronological holdout per horizon and baselines; all-zero actuals give unavailable WAPE; 3.6. |
| BR-PLAN-003 | PARTIALLY IMPLEMENTED | M13, sparse planning. Reorder parameters exist. Configurable policy and explicit manual fallback for new SKUs with no fabricated accuracy; 3.3/3.6. |
| BR-KPI-001 | PARTIALLY IMPLEMENTED | M12, trusted metrics. Period UI lifecycle and many definitions present; enforce scope, approved event dates and value completeness; 3.0 before later dashboards. |
| BR-KPI-002 | PARTIALLY IMPLEMENTED | M12, net earnings/service interpretation. Tie net posted sales to credits and captured costs; prove promised vs actual date coverage and zero denominator handling; 3.4/3.5. |
| BR-AI-001 | PARTIALLY IMPLEMENTED | M15, authorized factual grounding. Bounded context and advisory route exist; include warehouse-filtered data and enforce metric provenance before model call/display; 3.0/3.7. |
| BR-AI-002 | FULLY IMPLEMENTED | M15, documented lifecycle/ownership/quota/provenance and historical regression coverage. Repeat with synthetic tenant scope and provider outage before Phase 3 release; 3.0 regression. |
| BR-AI-003 | PARTIALLY IMPLEMENTED | M14/M15, scenario trust. Deterministic snapshots and mock provenance exist; add explicit alternatives, field linkage and missing data handling across channels; 3.7. |

## Executive assessment

The baseline implements an integrated demo from PO receipt through stock issue, billing, collections and returns, with selected concurrency and mock AI recovery evidence. The most consequential gaps are warehouse assignment enforcement, a legacy transfer path that bypasses transit, incomplete inventory value reconciliation, full payment allocation versus unapplied cash policy, and delivery failure without verified recovery custody. Customer and driver ownership controls provide patterns to extend. Production readiness remains unverified for deployment, legal, security breadth, historical reporting correctness, accessibility and UAT.

Four perspectives support the release decision. Functional readiness supports the documented demo workflows. Technical readiness supports an evolutionary architecture and has historical PostgreSQL rehearsal evidence. Security readiness for warehouse-scoped operation is incomplete. Business readiness for accounting and custody depends on explicit owner decisions. Quantitative coverage counts the approved rule IDs equally and reports status counts only. It measures traceability, while historical test coverage and production readiness remain separate.

The [workflow map](DISTRIBUMIND_PHASE3_WORKFLOW_AND_RBAC.md) records the six lifecycles and current breaks. The [requirements and calculations](DISTRIBUMIND_PHASE3_BUSINESS_REQUIREMENTS.md), [architecture](DISTRIBUMIND_PHASE3_ARCHITECTURE_BLUEPRINT.md), [database design](DISTRIBUMIND_PHASE3_DATABASE_DESIGN.md), [roadmap](DISTRIBUMIND_PHASE3_IMPLEMENTATION_ROADMAP.md) and [acceptance plan](DISTRIBUMIND_PHASE3_ACCEPTANCE_TEST_PLAN.md) use the same evidence IDs.


## Research source register

Access date for all entries is 2026-12-08. High confidence denotes support for the stated source finding. Product transferability is qualified in each row. A dash indicates the publication date was unavailable in the consulted extract. Vendor material illustrates a practice. Forecasting and finance texts support methods, and project-specific thresholds require local approval. No interviews, local pilot measurements or compliance assessment were conducted.

| ID | Publisher, source/version and section | Finding, application and limitation | Confidence |
|---|---|---|---|
| S01 | IFRS Foundation, [IAS 2 Inventories](https://www.ifrs.org/issued-standards/list-of-standards/ias-2-inventories/), About and history, revised 2003 | Weighted average for interchangeable stock, acquisition cost, NRV and related expense timing support costing and impairment. Exact warehouse pool and legal applicability are local decisions. | High |
| S02 | Odoo, [Average price on returned goods](https://www.odoo.com/documentation/18.0/applications/finance/accounting/get_started/avg_price_valuation.html), v18, supplier return use case | Vendor practice distinguishes vendor settlement price and AVCO valuation in returns. It does not authorize undoing historical receipts or COGS. Search-rendered primary text available when direct fetch failed. | High |
| S03 | Microsoft, [Warehouse management overview](https://learn.microsoft.com/en-us/dynamics365/supply-chain/warehousing/warehouse-management-overview), work templates and operations, — | Sequenced work, locations and exceptions support queues and eligibility. Exact roles are local. | High |
| S04 | Microsoft, [Wave creation and processing](https://learn.microsoft.com/en-us/dynamics365/supply-chain/warehousing/wave-processing), create/process waves, — | Reservation before sales wave release supports the warehouse release gate. Wave automation is optional. | High |
| S05 | Oracle, [Set Up Promising Rules and Sourcing Rules](https://docs.oracle.com/en/cloud/saas/supply-chain-and-manufacturing/26d/faiom/set-up-promising-rules-and-sourcing-rules-for-order-management.html), 26D, setup summary | On-hand, transit and document supply can contribute to ATP, with sourcing rules. Supports dated supply and alternatives, without endorsing any local cost weights. | High |
| S06 | Microsoft, [Batch release of partially reserved transfer orders](https://learn.microsoft.com/en-us/dynamics365/supply-chain/warehousing/batch-release-of-partially-reserved-transfer-orders), applicability/fulfilment criteria, — | Partial release under fulfilment policy is an established pattern. Destination discrepancy accounting is local. | High |
| S07 | Odoo, [Reordering rules](https://www.odoo.com/documentation/18.0/applications/inventory_and_mrp/inventory/warehouses_storage/replenishment/reordering_rules.html), v18, min/max and forecast replenishment | Forecasted stock and order multiples support configurable min/max. Statistical safety-stock method is a separate decision. | High |
| S08 | Microsoft, [Credit and collections overview](https://learn.microsoft.com/en-us/dynamics365/finance/accounts-receivable/cm-credit-and-collections-overview), credit and aging, — | Role-based collections and credit controls support Finance ownership. Company's exposure and approval rules come from E01. | High |
| S09 | Microsoft, [Cash flow forecasting](https://learn.microsoft.com/en-us/dynamics365/finance/cash-bank-management/cash-flow-forecasting), liquidity and source transactions, — | Model includes liquidity, AR, AP and other source transactions. Missing bank/AP data makes a total cash projection incomplete. | High |
| S10 | OpenStax, [Principles of Finance chapter 7](https://openstax.org/books/principles-finance/pages/7-summary), TVM sections, 2022 | Discount/compound dated cash flows consistently. ACT/365F and rate source are E01 conventions. | High |
| S11 | Google, [OR-Tools Vehicle Routing Problem](https://developers.google.com/optimization/routing/vrp), routing examples and variants, — | Distance matrices and routing constraints support feasibility and solution options. No local distance, duration or solver accuracy implied. | High |
| S12 | Hyndman and Athanasopoulos, [Forecasting: Principles and Practice](https://otexts.com/fpptr/tscv.html), 3rd edition, rolling origin | Walk-forward evaluation avoids look-ahead; performance depends on local observations and horizon. | High |
| S13 | OWASP, [Authorization Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html), object checks, least privilege, deny default, — | Enforce record checks per request. Actual hierarchy and separation of duties remain E01 decisions. | High |
| S14 | NIST, [AI RMF Core](https://airc.nist.gov/airmf-resources/airmf/5-sec-core/), Govern/Map/Measure/Manage, framework 2023 | Supports ownership, provenance, evaluation, monitoring and outage planning. Voluntary framework. | High |
| S15 | Odoo, [Landed costs](https://www.odoo.com/documentation/19.0/applications/inventory_and_mrp/inventory/inventory_valuation/landed_costs.html), v19, split methods and validation | Documents allocation by weight, value, volume or quantity and separate adjustment. Source-rendered search verified, direct fetch failed. Use IAS 2 and Finance policy to establish eligible charges. | High |
| S16 | IFRS Foundation, [IFRS 15](https://www.ifrs.org/issued-standards/list-of-standards/ifrs-15-revenue-from-contracts-with-customers/), About, issued 2014 | Revenue timing follows transfer of control. Supports approved trigger distinct from technical shipment; no Egyptian applicability finding. | High |
| S17 | Microsoft, [Accounts payable invoice matching](https://learn.microsoft.com/en-us/dynamics365/finance/accounts-payable/accounts-payable-invoice-matching), three-way matching, — | Receipt/order/invoice comparison supports future external AP reconciliation. AP capability remains outside demo scope unless approved. | High |
| S18 | GS1, [Global Traceability Standard](https://ref.gs1.org/standards/global-traceability/#page=28), traceable identification/events, v2, and Odoo [removal strategies](https://www.odoo.com/documentation/19.0/applications/inventory_and_mrp/inventory/shipping_receiving/removal_strategies.html), v19 | Lot-level provenance and FEFO ordering support controlled stock rotation. Product obligations depend on sector/jurisdiction. | High |
| S19 | OpenStax, [Working Capital](https://openstax.org/books/principles-finance-2e/pages/19-1-what-is-working-capital), 2e, cash cycle, and [Inventory Management](https://openstax.org/books/principles-finance-2e/pages/19-5-inventory-management), inventory costs | Period ratio alignment and order/holding cost tradeoff. Project must define matching denominators and capture source data. | High |
| S20 | Hyndman and Athanasopoulos, [Forecast accuracy](https://otexts.com/fpp3/accuracy.html), [exponential smoothing](https://otexts.com/fpp3/exponential-smoothing.html), and Hyndman [WAPE limitations](https://robjhyndman.com/hyndsight/wape.html), zero denominator and trending demand | Supports MAE, test samples, simple level models, and WAPE limitations. Requires actual demand series and same forecast horizon. | High |
| S21 | OECD, [SME characteristics in Egypt](https://www.oecd.org/en/publications/2025/06/sme-and-entrepreneurship-policy-in-egypt_cc4bfa71/full-report/sme-and-entrepreneurship-performance-and-characteristics-in-egypt_a963c2a5.html), 2025, CAPMAS 2017 wholesale/retail comparison | Supports relevance of productive operations for Egyptian SMEs. Combines retail and wholesale, historical aggregates neither measure workflow prevalence nor validate buyer demand. | High for aggregate, low for demand inference |
| S22 | Egyptian Tax Authority, [eInvoicing and eReceipt SDK](https://sdk.invoicing.eta.gov.eg/), API definition and releases, — | Production invoicing integration has a distinct official API. Taxpayer applicability, requirements, Egyptian accounting and privacy require specialist validation. | High for API existence |
| S23 | OWASP, [LLM Prompt Injection Prevention](https://cheatsheetseries.owasp.org/cheatsheets/LLM_Prompt_Injection_Prevention_Cheat_Sheet.html), prompt separation and independent permission enforcement, — | Treat supplied content and outputs as untrusted. Controls minimize impact without claiming immunity. | High |
| S24 | W3C, [WCAG 2.2](https://www.w3.org/TR/WCAG22/), recommendation 2024-12-12, keyboard, focus, reflow and status messages | Establishes testable accessibility criteria. Target is proposed pending owner acceptance. | High |
| S25 | IFRS Foundation, [IFRS 9 Financial Instruments](https://www.ifrs.org/issued-standards/list-of-standards/ifrs-9-financial-instruments/), issued 2014, impairment | Formal impairment and operational credit risk are distinct workstreams. Accounting adoption remains outside current approval. | High |
| S26 | Microsoft, [ABC Analysis](https://learn.microsoft.com/en-us/dynamics365/business-central/inventory-powerbi-abc-analysis), configurable sales value bands, 2026 | Demonstrates cumulative-value classification. Local consumption value basis and XYZ cutoffs are proposed analytics choices. | High for ABC; XYZ thresholds research pending |
| S27 | Pearson, [Inventory Control Models](https://faculty.fortlewis.edu/huggins_e/inventory.pdf#page=6), chapter 12 basic EOQ and assumptions, — | Constant-demand order/holding cost tradeoff. Use only with measured inputs and constraints. | High |
| S28 | Central Bank of Egypt, [Monetary Policy Report Q3 2026](https://www.cbe.org.eg/-/media/project/cbe/listing/publication/monetary-policy-report/2026/monetary-policy-report---mpr-q3-2026.pdf), inflation reporting | Source for dated inflation assumptions where suitable. CPI is a general price index, while business-specific purchasing costs and nominal discount rates need separate inputs. | High |
| S29 | PostgreSQL, [Range Types](https://www.postgresql.org/docs/16/rangetypes.html), range constraints and overlap operators | Supports explicit half-open scheduling intervals. Validate supported version/extension before relying on a particular database constraint. | High |

Egyptian regulatory applicability, vendor risk/benchmark values, turnover denominator policy for incomplete history, supplier score thresholds and local customer adoption remain research or owner validation tasks. International standards are design evidence here. Regulatory review, owner decisions, and production UAT remain later gates.


### Additional targeted evidence

| ID | Publisher, title and section | Finding, applicability and limitation | Confidence |
|---|---|---|---|
| S30 | Jain, Rudi and Wang, INFORMS Operations Research, [Demand Estimation and Ordering Under Censoring](https://pubsonline.informs.org/doi/10.1287/opre.2014.1326), abstract, 2015 | Stockout timing informs demand estimation when sales are censored. Supports capturing availability, with estimation model and local transferability subject to validation. | High |
| S31 | Microsoft, [Safety stock fulfillment for items](https://learn.microsoft.com/en-us/dynamics365/supply-chain/master-planning/safety-stock-replenishment), planning treatment, — | Supports treating safety stock as an explicit planning policy. Threshold, service and uncertainty methods still require owner validation. | High |

### Module coverage crosswalk

| Existing module labels from E02 | Current entry points and evidence |
|---|---|
| Products, Categories and supplemental Units | `/products`, `/categories`, `/units` (M02), frontend ModulePage, V1/V9. |
| Suppliers and Purchase Orders | `/suppliers`, `/purchase-orders` (M03), ModulePage and ProcurementDialog. |
| Goods Receipts, Warehouses and Inventory | `/goods-receipts`, `/warehouses`, `/inventory` (M04–M06), ModulePage and InventoryPage. |
| Customers and Price Lists | `/customers`, `/price-lists`, `/pricing/quote` (M07), ModulePage and PricingPage. |
| Sales Orders and Fulfilment | `/sales-orders` and `/{id}/fulfil` (M08), SalesOrdersPage normal and fulfilment routes. |
| Invoices and Payments | `/invoices`, `/payments`, `/customers/{id}/credit-status` (M09), BillingPage and order/customer contexts. |
| Delivery Plans and Vehicles | `/delivery-plans`, `/vehicles` (M11), DeliveryPlansPage and fleet workspace. |
| Returns | `/returns` (M10), ReturnsPage. |
| Demand Planning, Profitability and What-If | `/inventory/demand-plan`, `/analytics/profitability`, `/scenarios` (M12–M14), dashboard/planning, ProfitabilityPage and ScenariosPage. |
| Users, Roles and Audit Log | `/users`, `/roles`, `/audit-events` (M01/M16), ModulePage; roles list and grants, custom role editor out of scope. |
| Supplemental dashboard, assistant, notifications and operational settings | `/analytics/workspace`, `/assistant/conversations`, `/notifications` (M12/M15/M16). Values in `system_settings` and `shared/settings/SystemSettingsService.java` affect reservation, discounts and overload; approval and rollout must treat policy changes as controlled events. |

### High-impact discrepancies and security checks

- The proposed RBAC table still lists fleet CRUD under DELIVERY, while the V26 role and current VehicleController require DELIVERY_COORDINATOR. DeliveryPlanController grants general reads when the account has Manager, Coordinator, Warehouse or Finance even if it is also a driver. Pure drivers remain assigned-scope. Stop mutations still require an assigned driver. Decide how dual roles combine at warehouse cutover, and test both capabilities independently. The RBAC notes also describe Sales Rep delivery visibility, while the delivery controller's allowed role set excludes Sales Rep.
- The REST catalogue's older dashboard note calls financial and delivery counts unavailable. DashboardService now returns issued invoice totals and completed-plan delivered counts. Its on-time flag compares local delivered date to plan day, not a recorded customer promise. Its `warehouseId` does not scope global master/open-PO totals or period PO count. Label mixed scope or split queries before warehouse-facing reuse.
- V12 reservation constraint and service guards provide integrity but absence of new privileged database enforcement remains a deployment verification item. In `InventoryBalanceRepository.applyTransferIn`, a transfer into an already costed pool preserves its prior average. Source 100×10, destination 100×20, transfer 10: the outgoing ledger carries 100. Destination projection adds 200 and source falls 100, implying 3,100 total valuation where the transfer should conserve the 3,000 carrying value. This is a static fixture from reviewed SQL, not an observed production balance. `RETURN_IN` shares this projection path. Review unknown-cost inbound on the same path.
- Current [frontend session contract](Frontend/README.md) stores JWTs in script-readable session storage. [SecurityConfig](Backend/src/main/java/com/distribumind/modules/auth/infrastructure/security/SecurityConfig.java) uses stateless bearer security and configured CORS. Backend registration fixes the default role, and V27 stores peer rate windows; trusted reverse proxy behavior and endpoint exposure remain deployment checks. Review token rotation/deactivation, HTTPS/origins, retention and private AI ingress before production.
- Manager-wide scenario workspace and creator-scoped assistant history have different intended audiences. Scope scenario list/detail/run/explain with explicit ownership or an approved shared visibility policy. Confirm field-level context coverage and logging redaction before live provider use.

### Resume checklist

- [x] Pin HEAD and cached remote trees, then verify the seven-document worktree boundary.
- [x] Index original policy, prior test claims, PDF/ERD material, migrations and current API/UI evidence.
- [x] Review all 22 historical module labels plus supporting dashboard, assistant and notification areas, and trace all 59 approved BR IDs.
- [x] Verify original research register S01–S15 and record targeted additional evidence S16–S31. S02/S07/S15 include usable primary search-rendered material where needed.
- [x] Save Phase 3 requirements, architecture, database, workflows, roadmap and acceptance specifications.
- [ ] Reproduce decision gates against approved disposable runtime after authorization. No current audit runtime execution evidence.
- [x] Confirm live GitHub main and merge commit lineage for PR #8.
- [ ] Receive decisions D01–D08/OD02–OD04, validate target-distributor practices and policy thresholds, and establish Egyptian release requirements separately. Phase 3 implementation awaits explicit approval.


### Closeout evidence

The 59-rule denominator contains one fully implemented, 31 partially implemented, 22 absent, four conflicting and one incorrectly implemented. No rules were omitted or marked not applicable. The individual acceptance assertions remain prospective even where adjacent historical tests exist. This count is an implementation-status distribution with no weighting or overall completion percentage.

Static closeout validated the exact 59 policy IDs, 31 research entry IDs, local Markdown links, table widths, balanced fences and six independent Decimal examples. `node --check verification/phase21/browser.mjs` passed syntax validation without running the harness. `git diff --exit-code HEAD --` confirmed tracked files are unchanged. Git status lists exactly seven untracked planning Markdown files. No source, configuration, migrations, dependencies or database records changed. No provider request, service startup, commit, push or merge occurred. Prior integration and browser results remain attributed to E02.

Later reviewers can start from the pinned tree, this rule matrix, the acceptance test IDs and D01–D08/OD02–OD04. Reopen a package only when its source tree, policy, source applicability or runtime evidence changes.

