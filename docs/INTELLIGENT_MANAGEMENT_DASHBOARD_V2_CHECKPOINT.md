# Intelligent Management Dashboard V2 checkpoint

## Entry gate · 18 December 2026

The current priority branch is `feature/academic-priority-features`. The final Assistant V2 and What-If V2 checkpoints, isolated API results, Java regression logs and authenticated Chrome evidence were inspected and resolve. Both acceptance gates passed. Forecaster V1 and V2 previews are still running on the original 90 and 94 loopback endpoints. Management Dashboard V2 reserves unused loopback ports 15897, 18897, 18097, 55497 and 19897 for its separate isolated run.

[Assistant V2 acceptance](ENHANCED_AI_ASSISTANT_V2_CHECKPOINT.md) · [What-If V2 acceptance](ENHANCED_WHAT_IF_V2_CHECKPOINT.md) · [BI metric definitions](BI_FINANCIAL_INTELLIGENCE_CHECKPOINT.md)

## Implementation status

The executive dashboard, dedicated forecast request, recommendation rules, scope-aware links and role views passed isolated acceptance. The interrupted final run completed 39 focused Java tests without failures or skips, including the sales workflow regression, and stopped at a new fulfilment aggregate that referenced the wrong line foreign key. The query now uses the published `sales_order_id` column. A new guarded restore verified the corrected package, including the aggregate, BI and Assistant numerical parity, historical period versus current balances, seven authenticated role views, mobile and service outage. The 26 frontend tests, lint, production build and 21 Python tests passed before interruption. The Java package was rebuilt after correcting the SQL. No database migration or dependency was added.

## Verification evidence

- [39 focused Java tests, including Sales workflow](../artifacts/academic-priority/dashboard-v2-bddf0d7831/java-regression.log)
- [Final API results](../artifacts/academic-priority/dashboard-v2-b9ff9b1c11/dashboard-v2-results.json)
- [Executive overview](../artifacts/academic-priority/dashboard-v2-b9ff9b1c11/manager-overview-desktop.png) · [Financial intelligence](../artifacts/academic-priority/dashboard-v2-b9ff9b1c11/manager-financial-desktop.png) · [Demand outlook and scenarios](../artifacts/academic-priority/dashboard-v2-b9ff9b1c11/manager-outlook-desktop.png)
- [Warehouse dashboard](../artifacts/academic-priority/dashboard-v2-b9ff9b1c11/warehouse-desktop.png) · [Mobile manager](../artifacts/academic-priority/dashboard-v2-b9ff9b1c11/manager-mobile.png)
- [Preview startup and login](../artifacts/academic-priority/dashboard-v2-26dc69f121/preview-check.txt)

The final isolated restore passed receivables, allocated collections, valuation, comparable sales, forecast parity, known/unknown financial coverage, recommendation rules, scenario ownership and scope checks. The business-record fingerprint was unchanged. The sparse baseline retained its limited confidence, and a simulated forecast service outage returned unavailable forecast values while the main dashboard remained available.

## Metric contract

| Area | Definition and source |
|---|---|
| Net invoiced sales | BI `SalesIntelligence` issued invoice totals less approved credits during the selected reporting period. |
| Comparable growth | BI equal-length preceding period, with unavailable growth if its net denominator is nonpositive. |
| Gross contribution and margin | BI net amounts less recorded fulfilment cost and eligible return adjustments, with missing-cost suppression. Excludes operating expenses. Product detail may be incomplete where credits are unattributed. Product cards show billed line amounts from the existing bounded BI ranks. |
| Receivables and aging | Current issued invoice settlement balances through `ReceivablesRepository` and BI. Current Cairo date defines aging. |
| Recorded, allocated and unapplied payments | Company-wide receipt-period cohort from BI, using current allocation state. Scoped warehouse views omit company cash. |
| Inventory quantities | Active monitored product-location pairs from `inventory_stock_health`, grouped by unit. Available equals physical less reserved. Unknown balances remain unavailable. |
| Known inventory value | BI warehouse balance known-value subtotal. Positive positions missing complete valuation are counted. Held transfer quantities are within transit custody and excluded from sellable availability. Legacy transfers without custody valuation are counted separately. |
| Open sales | Confirmed and partially fulfilled orders within the existing Sales Order visibility predicate. Line quantities group ordered, issued and outstanding units separately. |
| Procurement | Existing open-order statuses and scope. Selected-site counts use active receiving allocations or receipt associations. Current inbound authority uses the active approved allocation balance, with posted physical quantity versus remaining authority, grouped by unit. Posted receipt counts use received date. |
| Delivery | Existing plan visibility predicate. Plans, delivered stops and exceptions use selected planned dates, with current pending stops on planned, assigned or dispatched plans. A stock issue is tracked by the fulfilment service. Delivery progress uses existing stop states. |

## Roles

- Manager, Finance and Super Admin receive the authorized BI financial and operational projection. Only Manager receives scenario history and the Manager forecasting capability. Super Admin and Manager retain Assistant access. Finance accesses the source BI workspaces.
- Admin receives monitored stock and permitted open procurement counts with a stock-health Assistant suggestion. The existing legacy dashboard API contracts are retained.
- Purchasing receives authorized stock, procurement and receiving authority. Its forecast endpoint uses assigned source warehouse scope. Warehouse receives assigned-site stock, procurement, receiving, sales and delivery. Sales Rep receives orders and quantities for assigned customers.
- Scope filters are bound UUIDs and must occur in the principal's visible warehouse set. The individual source queries apply their own role and relationship predicates. Driver-only accounts do not receive this V2 dashboard. Existing login destinations for operational roles stay in place.

## Recommendations and forecasting

| Priority | Deterministic rule |
|---|---|
| ACT | At least one monitored out-of-stock physical position, or positive current overdue receivables. |
| REVIEW | Low or fully reserved stock, positive balances with incomplete valuation, current pending delivery stops, or an evaluated forecast whose shortage exceeds zero. |
| MONITOR | Open sales or purchase commitments, or forecast evidence with limited confidence, unavailable history, deferred computation or service failure. |

Each recommendation contains a reason, supporting measure when available, the reporting date and scope, and an authorized workflow link. No scored risk model or ERP action is invoked. Main reports use one read-only repeatable-read snapshot. Forecasting uses separate explicitly refreshed batches of one warehouse and up to three selected products, an admission semaphore, a 12-second soft dispatch budget and the existing bounded AI client timeout. A failed provider ends dependent calls in the batch; skipped products are explicitly reported. The horizon is 30 days using the latest 90 completed Cairo calendar days. It retains source confidence, model, limits and unavailable values. Refreshing the core page never launches a forecast.

The dashboard's recent-scenario projection reads up to three saved results owned by the current Manager at company scope and labels them hypothetical. The Assistant link carries an editable question using the selected report dates and warehouse code. Spring's existing Assistant rules reauthorize the request and compute the same BI figures. BI and Forecasting links preserve relevant source inputs, and Stock Health links retain the selected warehouse. No live provider calls occur in acceptance.

## Changed files

- Analytics service: `ManagementDashboard.java`, `ManagementForecast.java`, `BusinessIntelligence.java`
- Analytics presentation: `ManagementDashboardController.java`, `ManagementDashboardDtos.java`
- Existing services and repositories: `SalesOrderService.java`, `SalesOrderRepository.java`, `PurchaseOrderService.java`, `PurchaseOrderRepository.java`, `DeliveryPlanService.java`, `DeliveryPlanRepository.java`, `ScenarioService.java`, `ScenarioRepository.java`
- Backend tests: `ManagementForecastTest.java`, `DisposablePostgres.java`
- Frontend: `src/app/App.jsx`, `src/app/Shell.jsx`, `src/features/dashboard/Dashboard.jsx`, `src/features/dashboard/dashboardRequests.js`, `src/features/dashboard/managementDashboard.css`, `src/features/intelligence/IntelligencePage.jsx`, `src/features/assistant/AssistantPage.jsx`, `src/features/modules/StockHealthPage.jsx`, `src/features/modules/DemandForecastingDevelopment.jsx`, `test/dashboardRequests.test.js`
- Verification: `verification/academic_priority/dashboard_v2_acceptance.py`
- Documentation: `docs/INTELLIGENT_MANAGEMENT_DASHBOARD_V2_CHECKPOINT.md`, `DISTRIBUMIND_ACADEMIC_RELEASE_ROADMAP.md`, `DISTRIBUMIND_ACADEMIC_PRIORITY_HANDOVER.md`

## Windows CMD preview

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
python -B verification\academic_priority\dashboard_v2_acceptance.py --fresh --preview
```

Open `http://127.0.0.1:15897/login`, use the disposable Manager credentials in the printed `preview-login.txt` path, and select Dashboard. This uses the guarded 55497 PostgreSQL cluster, 18897 Spring API, 18097 Mock AI and the build pointer `artifacts/academic-priority/dashboard-v2-build.txt`. Ctrl+C stops this preview's own services.

## Remaining limits

Forecasting is advisory and evaluated only on explicit selected-product requests. There is no background catalog prediction or route optimization. Stock-health quantities include monitored active product-site positions. Company known stock value covers recorded warehouse balances, and transit custody detail is separate. Delivery status is based on existing plan and stop records. Phase D remains deferred. Production-scale load testing and presentation deployment are separate gates.
