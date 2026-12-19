# BI and Financial Intelligence checkpoint

## Current state

The Printable Sales Invoices entry gate passed. The Phase E and V46 invoice evidence remains in [the Phase E checkpoint](PHASE_3_0_E_CHECKPOINT.md) and [the invoice checkpoint](PRINTABLE_SALES_INVOICES_CHECKPOINT.md). The read-only Manager, Finance and Super Admin workspace passed fresh-install and populated V46 BI and authorization acceptance on 14 December 2026.

- Backend changes add `BusinessIntelligence`, `SalesIntelligence`, `FinancialModels` and `IntelligenceController`. The report reuses the fulfilment cost expression in `ProfitabilityService`, the settlement views through `ReceivablesRepository`, and `CreditExposureService`.
- The frontend workspace is under `Frontend/src/features/intelligence`, with routing and role-visible navigation in `App.jsx` and `Shell.jsx`.
- Verification lives in `verification/academic_priority/bi_acceptance.py` and `FinancialModelsTest`. No migration was added. The migration package must contain V1–V39 and V44–V46. V40–V43 remain reserved for Phase D.
- The reported default-filter failure came from joining a receipt item to a product through a nonexistent column. The query now uses `purchase_order_items.product_id` for the product join and filter. Supplier receipt and commitment aggregation remain enabled.

## Authorization

| Authority | Effective eligibility |
|---|---|
| Admin | Existing dashboard, master-data and account administration, notifications and the limited Assistant context. Advisory OR is available. BI, invoice and payment reads require the appropriate business role. |
| Super Admin | Dashboard and company-level oversight reads for BI, profitability, customers and credit, sales and fulfilment, inventory and transfers, goods receipts, procurement, invoices and payments, pricing, suppliers, returns and delivery. Advisory OR and the limited Assistant context are available. |
| Business roles | Existing application permissions, assignments and limits. The live role and the original business action guard govern postings, approvals, dispatch, inventory and financial mutations. |

Bootstrap provisions only `SUPER_ADMIN`. Separate assignment of a business role is required for operational actions and uses the existing audited account administration path. Self-management remains blocked, and role changes revoke active sessions. Assistant conversation ownership and manager-only context remain enforced. Warehouse oversight grants read visibility and leaves live site assignment and role checks in the operation path.

## Calculations and coverage

| Topic | Definition and constraints |
|---|---|
| Sales and profitability | Issued invoice amounts by issue date, less approved credit notes by posting date. Captured issue costs come from the fulfilment-linked inventory operation, with the recorded fulfilment cost used for historical transactions lacking an operation link. Recognized sellable returns reverse their captured cost. Contribution is adjusted net sales less recognized COGS. Margin is available when COGS is complete and net sales are positive. Unattributed credits remain in aggregate reporting and can prevent adjusted product reporting. |
| Comparative sales | Compare to the immediately preceding equal-length date range. Growth and concentration require a positive denominator. Invoiced quantities are grouped by unit before returns. |
| Inventory | Current sellable balance, reserved quantity and the difference available for sale. Valuation uses recorded carrying values and discloses missing values. Slow-moving detection requires at least 90 days of observed ledger history and no recent sales issue. Separate custody and in-transit records do not increase availability. |
| Procurement and delivery | Procurement receipt trends reflect net accepted posted receipts after compensation. Pending purchase value reflects unreceived quantities on approved open orders. Delivery counts use recorded stop status and compare verified completion to the planned local date. |
| Receivables | Current outstanding issued invoices less applied payments and credits. Aging uses recorded due dates and Cairo dates. Upcoming collections are amounts contractually due within 30 days. Credit exposure and available credit come from the existing authority and remain company-wide. |
| Cash and working capital | Recorded receipts by payment date, shown with current allocation and unapplied amounts. Purchase commitments and scheduled collections are separate. Incomplete historical average receivables and inventory balances preclude supported turnover and days measures. Payable balances and period-matched payable costs are unavailable for DPO and CCC. |
| TVM | PV = FV ÷ (1 + r)^t. FV and required collection = PV × (1 + r)^t. NPV and discounted contribution sum signed present equivalents. Use an annual effective rate and either ACT/365F dates or one explicit fractional-year scale. Use a consistent nominal or real basis throughout. |
| Early payment | Compare present equivalents at one valuation date. Break-even discount = 1 − (1 + r)^−Δt. Implied annual cost = (normal amount ÷ discounted early amount)^(1/Δt) − 1, subject to numerical range. The comparison assumes payment on the entered dates. |

Calculations use 40-digit decimal working precision and round monetary outputs to piastres, half up. Individual displayed rows are rounded independently of the unrounded aggregate. Scenario bounds include EGP 1 billion per input, rates −99% to 500%, and 50 years. Date calculations use the approved convention in the [business requirements](../DISTRIBUMIND_PHASE3_BUSINESS_REQUIREMENTS.md). Financial references [OpenStax on NPV](https://openstax.org/books/principles-finance/pages/16-2-net-present-value-npv-method) and [OpenStax on working capital](https://openstax.org/books/principles-finance-2e/pages/19-1-what-is-working-capital).

## Recovery

Continue on `feature/academic-priority-features` in `DistribuMind-Priority`. The isolated build pointer is `artifacts/academic-priority/bi-build.txt`. The regular frontend build uses `VITE_API_BASE_URL=http://127.0.0.1:18889`. The alternate frontend build uses port 18890 and output `frontend-dist-alternate`. The alternate launcher uses disposable PostgreSQL, API, frontend and Chrome on 55490, 18890, 15890 and 19890, respectively. It leaves existing preview processes on the original ports running.

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
python -B verification\academic_priority\bi_acceptance.py --preview --fresh --alternate-ports
```

Open http://127.0.0.1:15890/login. Use the displayed Mock OTP with `or-manager@example.test` or `or-finance@example.test` for BI. Use `phase-e-super@example.test` to show administrative and enterprise oversight. Use `phase-e-admin@example.test` for the Admin dashboard, account workflows and advisory OR. In BI, select **Demonstration warehouse**, **OR-DEMO-SKU** and **Cairo Wholesale (BI demo)**, apply filters, and open the Profitability or Receivables tab. The calculator tabs include their own illustrative inputs. Run the launcher without `--preview` for verification. Omit `--fresh` and add `--regression` to verify populated V46 preservation and existing ERP workflows.

Copilot's Demand Forecasting placeholder and AI readiness files are preserved. The worktree contains no separate persistent demo launcher or seed package. The preview above seeds its own disposable data. Advanced AI integration still requires separate owner authorization, a scoped evaluation of approved BI data and local fallbacks, and explicit authorization for any live provider traffic. See the [AI readiness preflight](../AI-Service/README.md).

Historical quantity groupings use the current catalog unit for each product. Credit notes with no recorded posting date cannot be attributed to a reporting period. Credit utilization and review thresholds are evaluated one customer at a time. Cash reports cover customer receipts and outstanding invoice collections. Portfolio treasury positions and bank balances lack source records.

## Verification evidence

Frontend ESLint, all 12 frontend tests, and both loopback production builds passed. All 35 backend unit tests passed, including five financial model tests and nine aging boundary cases. Copilot's three AI preflight tests passed. The populated V46 run preserved 78 table fingerprints and passed all 55 ERP PostgreSQL regression tests. The package contains 42 byte-checked migrations, V1–V39 and V44–V46. The reserved V40–V43 range and existing standard-port preview were preserved.

The fresh Chrome run verified default, populated, combined filter, empty, loading and error states, the mobile viewport, all five BI tabs, Super Admin dashboard and BI, ordinary Admin BI denial and OR eligibility, and the downloadable A4 invoice. The API verified warehouse denies, the independent approval guard, role-change session revocation and unchanged financial and inventory fingerprints across advisory requests.

- Half-year scenario at 25% yielded collection PV **EGP 89,442.72**, nominal contribution **EGP 10,000.00**, and discounted economic contribution **−EGP 557.28**.
- The warehouse fixture yielded **EGP 900.00** net sales after **EGP 100.00** posted credit, **EGP 540.00** recorded COGS and **EGP 360.00** contribution. Outstanding AR was **EGP 650.00** after the partial payment and credit. The company receipt cohort included **EGP 50.00** unapplied cash.
- The OR transportation scenario returned **EGP 3,100.00** against a feasible **EGP 6,000.00** baseline. Admin and Super Admin also received the verified solution.
- Build pointer resolves to `artifacts/academic-priority/bi-build-17502ec5`. Fresh acceptance, PDF and screenshots are in `artifacts/academic-priority/bi-verify-fe58eb0e26`. The combined populated preservation and browser rerun is in `artifacts/academic-priority/bi-verify-02dd711ac2`. The native regression evidence is in `artifacts/academic-priority/bi-verify-e80272fd19`.

## Changed-file inventory

Existing unrelated changes remain in the worktree. These are the files touched for BI and its authorization correction.

### Backend BI and finance

Relative to `Backend/src/main/java/com/distribumind/modules/`.

- `analytics/application/service/BusinessIntelligence.java`
- `analytics/application/service/SalesIntelligence.java`
- `analytics/application/service/ProfitabilityService.java`
- `analytics/presentation/controller/IntelligenceController.java`
- `finance/application/service/FinancialModels.java`
- `finance/infrastructure/persistence/ReceivablesRepository.java`

### Backend authorization and isolated preview

Relative to `Backend/src/main/java/com/distribumind/modules/`.

- `analytics/presentation/controller/DashboardController.java`
- `analytics/presentation/controller/ProfitabilityController.java`
- `assistant/AssistantController.java`
- `assistant/AssistantService.java`
- `auth/application/service/MockOtpMode.java`
- `customers/application/service/CustomerService.java`
- `customers/presentation/controller/CustomerController.java`
- `delivery/application/service/DeliveryPlanService.java`
- `delivery/presentation/controller/DeliveryPlanController.java`
- `delivery/presentation/controller/VehicleController.java`
- `finance/presentation/controller/BillingController.java`
- `finance/presentation/controller/CreditExposureController.java`
- `inventory/application/service/transfer/StockTransferService.java`
- `inventory/presentation/controller/InventoryController.java`
- `inventory/presentation/controller/StockHealthController.java`
- `inventory/presentation/controller/transfer/StockTransferController.java`
- `optimization/OptimizationController.java`
- `optimization/OptimizationService.java`
- `pricing/presentation/controller/PricingController.java`
- `procurement/application/service/receiving/GoodsReceiptService.java`
- `procurement/presentation/controller/PurchaseOrderController.java`
- `procurement/presentation/controller/receiving/GoodsReceiptController.java`
- `returns/application/service/ReturnService.java`
- `returns/presentation/controller/ReturnController.java`
- `sales/application/service/SalesOrderService.java`
- `sales/presentation/controller/SalesOrderController.java`
- `suppliers/presentation/controller/SupplierController.java`
- `warehouses/application/service/WarehouseAccess.java`
- `warehouses/presentation/controller/WarehouseController.java`

### Frontend

Relative to `Frontend/src/`.

- `app/App.jsx`
- `app/Shell.jsx`
- `features/assistant/AssistantPage.jsx`
- `features/intelligence/IntelligencePage.jsx`
- `features/intelligence/FinancialCalculators.jsx`
- `features/intelligence/Reports.jsx`
- `features/intelligence/reportUi.jsx`
- `features/intelligence/intelligence.css`
- `features/optimization/OptimizationPage.jsx`
- `features/modules/BillingPage.jsx`
- `features/modules/DeliveryPlansPage.jsx`
- `features/modules/InventoryPage.jsx`
- `features/modules/ModulePage.jsx`
- `features/modules/PricingPage.jsx`
- `features/modules/ProfitabilityPage.jsx`
- `features/modules/ReturnsPage.jsx`
- `features/modules/SalesOrdersPage.jsx`

### Verification

- `Backend/src/test/java/com/distribumind/modules/analytics/application/service/ReceivableAgingTest.java`
- `Backend/src/test/java/com/distribumind/modules/finance/application/service/FinancialModelsTest.java`
- `Backend/src/test/java/com/distribumind/shared/integration/DisposablePostgres.java`
- `verification/academic_priority/bi_acceptance.py`
- `verification/academic_priority/or_workspace.py`
- `verification/academic_priority/phase_e.py`

Documentation includes this checkpoint, `DISTRIBUMIND_ACADEMIC_RELEASE_ROADMAP.md` and `DISTRIBUMIND_ACADEMIC_PRIORITY_HANDOVER.md`.
