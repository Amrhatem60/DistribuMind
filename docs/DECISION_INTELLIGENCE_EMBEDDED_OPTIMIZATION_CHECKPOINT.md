# Decision Intelligence, Embedded Optimization & Forecasting UX Refinement

## Entry gate · 18 December 2026

All three prerequisite milestones passed isolated acceptance. The interrupted Dashboard V2 aggregate was corrected and the final API, browser and preview checks passed.

- [Enhanced AI Assistant V2](ENHANCED_AI_ASSISTANT_V2_CHECKPOINT.md)
- [Enhanced What-If V2](ENHANCED_WHAT_IF_V2_CHECKPOINT.md)
- [Intelligent Management Dashboard V2](INTELLIGENT_MANAGEMENT_DASHBOARD_V2_CHECKPOINT.md)

Work remains on `feature/academic-priority-features`. The five shared Java optimization engines and Forecasting V2 are the preserved calculation baseline. The owner approved Decision Intelligence terminology and removal of live mathematical formulation panels from the optimization workspace. The four staged implementation and acceptance steps completed.

## Implementation progress

- Stage A: Decision Intelligence names, business objectives and Advanced Optimization mode added on the compatible route. Live formulation panel and substitution link removed from the workspace. Existing formulation source and technical tests retained.
- Stage B: product, inventory and purchase draft context use the authorized Forecasting V2 result, with explicit EOQ assumptions and draft-only quantity application. Manager Assistant stock-allocation queries use the same solver with checked availability and explicitly supplied route costs. What-If and eligible forecasts can transfer advisory annual demand into the EOQ editor. Sales and delivery launch actions preserve source scope.
- Stage C: compact searchable forecast inputs, visible forecast boundary, model-error chart, coverage percentage, stock projection bars and inventory decision links are implemented. The six models and their calculation contracts are preserved.
- Stage D: final isolated acceptance passed. The latest run verified all five solver references, forecast and Assistant parity, product/inventory/PO context, draft application and invalidation, reserved-order transfer, What-If transfer and provider failure. As planned, loopback 15898/18898/18098/55498/19898 is separate from earlier previews. No migration or dependency was introduced.

## Implementation contract

The user-facing navigation and workspace are named **Decision Intelligence**. The compatible `/operations-research` route and existing `/api/v1/optimization/solve` contract remain available. Linear programming, transportation, warehouse allocation, resource allocation and analytical EOQ continue using the existing Java/ojAlgo implementation. Business objectives lead into editable scenario inputs, and the Advanced Optimization toggle exposes the technical model labels. The live formulation panel and objective-substitution link are removed from the rendered workspace. The formulation module, technical tests and academic derivations remain in the source tree.

| Entry point | Integrated behavior |
|---|---|
| Assistant | Manager natural-language distribution accepts an authorized product, demanded quantity and explicit warehouse-code unit rates. The server reads current positive availability at eligible operating warehouses, constructs one typed transportation problem, and invokes the existing solver. English and Arabic selectors and immediate supported optimization follow-ups are handled. Product mix and resource allocation request explicit contributions, costs, resource requirements and bounds; users may submit the existing compact typed solve body. |
| Purchasing | Manager or Purchasing can evaluate one product-site Forecasting V2 baseline, including available inventory, separate confirmed commitments and incoming authority, horizon shortage, remaining stock and EOQ. On a Purchasing draft form only, an evaluated eligible EOQ offers an explicit quantity-application button. It rounds up to the order unit precision. Changing the product clears a previously applied quantity. Draft save, independent approval and posting remain existing actions. |
| Products and Inventory | Product details and selected-product balances provide on-demand planning advice. The existing stock import loads eligible warehouse availability and actual unit settings into editable allocation or transportation scenarios. Missing lane costs stay blank. |
| Forecasting | Forecast results carry eligible annualized demand and entered EOQ costs into the existing EOQ editor. An evaluated result can seed an allocation requirement and rounds to the imported unit's whole-quantity rule when needed. Limited estimates keep a warning and require independent assumptions for an allocation. |
| Sales and delivery | Manager contribution-mix and transport launch actions are available. The selected authorized order exposes reserved quantity as an order-specific supply and requirement, with rate assumptions blank. Unreserved outstanding quantity can seed separate allocation from free stock. Delivery planning opens advisory transportation. |
| What-If | A calculated inventory alternative exposes its annualized demand via the shared ForecastService. The existing EOQ editor receives that hypothetical quantity, carries its provenance, and requests missing costs. |
| Dashboard | Authorized Manager planning shortcuts link to inventory allocation and purchasing optimization. Existing dashboard forecasts, recommendations and scenarios are preserved. |

The Forecasting V2 interface retains all four views and six models. The filter bar supports searchable product/warehouse choices. The history and forecast chart distinguishes the forecast boundary and preserves null history gaps. MAE comparison bars use actual model evaluation results, with the independent holdout shown where available. The inventory planning view includes projected remaining inventory, available stock, demand and shortage visual comparisons, and context links. The coverage view includes observed-day percentage and grouped observed-zero, missing and depletion evidence. Technical methodology remains expandable.

## Authorization and data limitations

The existing specialized solver authorization remains Manager, Admin and Super Admin. Product-specific ERP-assisted distribution requires Manager oversight. Purchasing forecasts and EOQ advice use the existing assigned-site forecast controls. The draft-only suggestion does not create a purchase order. No new role, migration, model or operational transaction was introduced. Existing Sales Rep privileges remain scoped and do not grant the specialized solver or company contribution access.

Transportation rates, supplier lead time, ordering/holding costs, and labor/resource consumption must be entered when authoritative inputs are unavailable. EOQ balances ordering and holding costs and is conditional on qualified forecasts when imported from ERP. Confirmed demand and authorized incoming supply remain separately labeled, so availability already excludes reservations. Projected remaining inventory describes an estimate before receipts. Current reserved-order context uses that order's reserved quantity separately from free inventory. Cross-site routing constraints, advanced dispatch planning, and linked delivery optimization requiring Phase D booking, recovery, custody or billing capabilities remain deferred.

## Changed files

- `Backend/src/main/java/com/distribumind/modules/optimization/EmbeddedOptimizationService.java`
- `Backend/src/main/java/com/distribumind/modules/assistant/AssistantQuestion.java`, `AssistantQueries.java`, `AssistantRecords.java`, `AssistantDecisionSupport.java`, `AssistantService.java`
- `Backend/src/main/java/com/distribumind/modules/planning/application/service/BusinessSimulation.java`
- `Backend/src/test/java/com/distribumind/shared/integration/DisposablePostgres.java`
- `Frontend/src/app/Shell.jsx`
- `Frontend/src/features/optimization/OptimizationPage.jsx`, `Editors.jsx`, `InventoryImport.jsx`, `optimization.css`, `ReplenishmentPanel.jsx`, `replenishment.css`
- `Frontend/src/features/modules/DemandForecastingDevelopment.jsx`, `demandForecasting.css`, `StockHealthPage.jsx`, `InventoryPage.jsx`, `ProcurementDialog.jsx`, `BusinessSimulationPage.jsx`, `SalesOrdersPage.jsx`, `DeliveryPlansPage.jsx`
- `Frontend/src/features/assistant/AssistantPage.jsx`, `Frontend/src/features/dashboard/Dashboard.jsx`
- `verification/academic_priority/decision_v2_acceptance.py`
- `docs/DECISION_INTELLIGENCE_EMBEDDED_OPTIMIZATION_CHECKPOINT.md`, `docs/OR_MATHEMATICAL_FORMULATION_CHECKPOINT.md`, roadmap and handover.

## Final acceptance evidence · 18 December 2026

- **Java**: 38 focused tests passed without failures or skips, covering the five-model solver, existing Assistant authorization and persistence, forecast and dashboard contracts, What-If, Finance, the AI integration client and the existing sales workflow regression. [Java regression](../artifacts/academic-priority/decision-v2-fc2fd87c2e/java-regression.log)
- **Python and frontend**: 21 controlled Python cases, 26 frontend tests, lint and production builds passed. Technical formula tests still pass. Vite reported the existing large-chunk advisory.
- **Numerical checks**: the transportation reference remained EGP 3,100, with EGP 2,900 savings. The four other deterministic reference objectives matched existing results. The ERP-based Manager Assistant scenario for 500 units at an explicit EGP 5 rate yielded EGP 2,500 in both English and Arabic, matching the direct solver. The forecast fixture returned 295.714 expected issues, 893 available units and an EOQ of approximately 599.821 EA. The draft explicitly received 600 EA. The sparse fixture suppressed EOQ and retained the limited-confidence warning. The saved hypothetical demand and reserved order context were checked in Chrome. [API evidence](../artifacts/academic-priority/decision-v2-eef6b43bee/decision-v2-results.json)
- **Security and resilience**: ordinary Admin was denied ERP-assisted allocation, Purchasing was denied the specialized solver and cross-site forecast, and purchase approval and receipt posting were denied to Purchasing. The existing independent workflow test passed. Changing product clears an applied suggestion; limited forecasts do not enable draft application. Stopping this run's Mock AI preserved the canonical Assistant allocation through local fallback; forecast unavailability remained explicit. The ERP business-record fingerprint was unchanged.
- **Browser**: Manager, Purchasing and Admin paths verified. Screenshots below are generated by Chrome from the restored academic dataset and synthetic fixtures.

| Evidence | Screenshot |
|---|---|
| Decision Intelligence workspace | [Business objectives](../artifacts/academic-priority/decision-v2-eef6b43bee/decision-workspace.png) |
| Transportation reference result | [Allocation and savings](../artifacts/academic-priority/decision-v2-eef6b43bee/decision-transportation.png) |
| Contextual replenishment | [Product](../artifacts/academic-priority/decision-v2-eef6b43bee/product-replenishment.png) · [Inventory](../artifacts/academic-priority/decision-v2-eef6b43bee/inventory-replenishment.png) |
| Purchase draft | [EOQ suggestion](../artifacts/academic-priority/decision-v2-eef6b43bee/purchase-draft-eoq.png) |
| Forecasting | [Overview](../artifacts/academic-priority/decision-v2-eef6b43bee/forecast-desktop-overview.png) · [Models](../artifacts/academic-priority/decision-v2-eef6b43bee/forecast-desktop-models.png) · [Inventory](../artifacts/academic-priority/decision-v2-eef6b43bee/forecast-desktop-inventory.png) · [Quality](../artifacts/academic-priority/decision-v2-eef6b43bee/forecast-desktop-quality.png) · [Mobile sparse](../artifacts/academic-priority/decision-v2-eef6b43bee/forecast-mobile-sparse.png) |
| Assistant | [ERP-based allocation](../artifacts/academic-priority/decision-v2-eef6b43bee/assistant-optimization.png) |

## Windows CMD preview

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
python -B verification\academic_priority\decision_v2_acceptance.py --fresh --preview
```

Open `http://127.0.0.1:15898/login`. Use the printed disposable Manager `preview-login.txt` path for Decision Intelligence and Dashboard. For the purchase draft demonstration use the printed `purchase-preview-login.txt` path and select Purchase orders → New purchase order. Select synthetic product FX2-STABLE and Cairo, then enter ordering cost 100 and annual holding cost 2. Use **Replenishment advice** and explicitly apply the result to the draft. The solver retains its original URL path `/operations-research`. The build pointer is `artifacts/academic-priority/decision-v2-build.txt`. Ctrl+C stops the preview's own isolated services.

The remaining limits are the documented Phase D-dependent capabilities and source-data constraints above. Provider validation used only Mock AI and controlled test responses. Operational deployment, live provider acceptance and production load testing remain separate owner gates.

[Verified preview startup and both logins](../artifacts/academic-priority/decision-v2-96fdbbb321/preview-check.txt). The 90 and 94 forecast preview listeners retained their original process IDs after isolation cleanup.
