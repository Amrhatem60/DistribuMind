# DistribuMind Persistent Academic Demo Guide

**Latest academic presentation, 19 December 2026:** use the verified isolated release with Mock OTP at `http://127.0.0.1:15889/login`, started using `python -B verification\academic_priority\academic_presentation_otp.py --fresh --preview` from the priority worktree. [Final academic handover](docs/FINAL_ACADEMIC_RELEASE_HANDOVER.md) contains the verified account files, OTP steps and shutdown instructions. The persistent environment below is preserved at its existing artifact version and was not restarted or modified for the final packaging.

## Demo endpoints

- Frontend: http://127.0.0.1:15892/login
- Backend: http://127.0.0.1:18892
- PostgreSQL: 127.0.0.1:55492
- Database: `academic_demo`
- Database user: `academic_demo`
- Mock AI: http://127.0.0.1:18092
- Health: http://127.0.0.1:18892/actuator/health
- AI readiness: http://127.0.0.1:18092/ready

The persistent PGDATA is under:

`artifacts/academic-demo/postgresql`

Runtime credentials, generated secrets and process PIDs are under ignored:

`artifacts/academic-demo/runtime`

Logs are under:

`artifacts/academic-demo/logs`

## Startup and shutdown

From Windows CMD at the repository root:

```bat
call .\START_DEMO.cmd
```

The start command validates the local toolchain and demo cluster, starts the selected backend and frontend artifacts, starts the configured AI mode and opens the login page. The final release artifacts are selected through the ignored `artifacts/academic-demo/runtime/release-build.txt` pointer. The database migration history is V1–V39 and V44–V46.

Stop only the demo-owned processes:

```bat
call .\STOP_DEMO.cmd
```

Restart:

```bat
call .\STOP_DEMO.cmd
call .\START_DEMO.cmd
```

Seed and enrichment each use a database marker and an atomic transaction. A restart reuses the existing records. Shutdown checks ownership of the actual listeners before stopping the demo services.

## Synthetic company

Example Distribution Company is a fictional Egyptian wholesale and distribution company:

- 3 operational warehouses: Cairo, Giza and Alexandria
- 24 synthetic products across 6 categories
- 6 suppliers
- 15 synthetic customers
- EGP pricing and credit terms
- 60 sales orders, 48 invoices and 48 payments
- 30 purchase orders and 26 goods receipts
- 72 warehouse stock balances
- 36 delivery plans: 24 completed and 12 assigned/pending
- 24 delivered and 12 pending delivery stops
- 10 approved returns and 10 credit notes
- 10 posted legacy stock transfers and 153 stock movements at the final backup
- 3 out-of-stock and 3 low-stock warehouse balances

The fixture uses fictional addresses and example.invalid identities. It does not represent an operational company or real customer.

## Demo accounts

Use Mock OTP. Enter the email, request sign-in code, and use the code displayed on the login screen.

| Account | Email | Role |
|---|---|---|
| Super Admin | demo.super@distribumind.test | SUPER_ADMIN |
| Administrator | demo.admin@distribumind.test | ADMIN |
| Manager | demo.manager@distribumind.test | MANAGER |
| Finance | demo.finance@distribumind.test | FINANCE |
| Purchasing | demo.purchasing@distribumind.test | PURCHASING |
| Cairo Warehouse | demo.warehouse.cairo@distribumind.test | WAREHOUSE |
| Giza Warehouse | demo.warehouse.giza@distribumind.test | WAREHOUSE |
| Alexandria Warehouse | demo.warehouse.alex@distribumind.test | WAREHOUSE |
| Sales Representative | demo.sales@distribumind.test | SALES_REP |
| Delivery Coordinator | demo.delivery.coordinator@distribumind.test | DELIVERY_COORDINATOR |
| Delivery Driver | demo.driver@distribumind.test | DELIVERY |

Mock OTP codes are isolated to the loopback demo and are not real identity verification.

## 5–7 minute presentation

1. Start from the login page and sign in as Manager.
2. Show the dashboard: active products, active customers, open purchase orders and low stock.
3. Open Procurement and show purchase orders and receiving evidence.
4. Open Inventory/Stock Health and show low-stock and out-of-stock examples.
5. Open Sales Orders and review one synthetic customer order.
6. Open Invoices and open printable invoice preview for `DM-INV-0002`.
7. Open Business Intelligence and show the default or expanded date range.
8. Open Operations Research, load the transportation demonstration and show EGP 3,100 versus EGP 6,000.
9. Switch to EOQ and show 1,000 units and EGP 2,000 annual cost.
10. Open What-If and show the saved synthetic vehicle scenario.
11. Open the AI Assistant and ask a supported English question.
12. Sign in as Super Admin and demonstrate account oversight without showing a bypass.
13. Compare Finance, Warehouse and ordinary Manager boundaries.

## Live transaction scenario

Use the persistent app for the preloaded examples. Rehearse a new transaction on a disposable restored copy.

1. Purchasing prepares the order and receiving plan. A separate Manager approves it.
2. The assigned Warehouse user records and posts the receipt. Inspect the balance and carrying value.
3. Sales or Manager confirms the order so the warehouse can pick reserved quantities and confirm packing.
4. The Delivery Coordinator creates and assigns a plan, then selects **Dispatch**. Dispatch verifies the vehicle load and posts inventory for the packed quantities exactly once.
5. The assigned Driver records delivery proof. The Delivery Coordinator can complete the plan.
6. Finance creates and issues the invoice for the delivered shipment. Finance records the receipt and allocates it to the issued invoice. Open the printable document from the invoice details.

The legacy direct fulfilment endpoint intentionally returns 409 for new issues. The new transaction passed through **Dispatch**, including payment allocation and PDF download. See the [final acceptance evidence](FINAL_ACADEMIC_ACCEPTANCE.md).

## Expected numerical results

| Check | Result |
|---|---|
| Historical invoices | EGP 140,100.00 |
| December invoices | EGP 25,922.00 |
| Recorded payments | EGP 50,921.00 |
| Allocated payments | EGP 30,011.00 |
| Unapplied payment evidence | EGP 20,910.00 |
| Approved credit ledger | EGP 529.00 |
| December approved credit ledger | EGP 291.00 |
| Receivable credit impact | EGP 366.00 |
| Available managed customer credits | EGP 163.00 |
| December invoice-line sales | EGP 22,140.00 |
| December recorded invoice-line COGS | EGP 7,302.00 |
| December invoice-line contribution | EGP 14,838.00 |
| December invoice-line contribution margin | 67.02% |
| Outstanding receivables | EGP 109,723.00 |
| Known inventory value | EGP 1,841,985.75 |
| Transportation optimum | EGP 3,100 |
| Transportation baseline | EGP 6,000 |
| Transportation savings | EGP 2,900 |
| EOQ quantity | 1,000 units |
| EOQ annual objective | EGP 2,000 |
| Completed deliveries | 24 plans |
| Delivered stops | 24 |

### Invoice statuses

- 10 paid
- 11 partially paid
- 14 unpaid
- 13 overdue

## Financial reconciliation

EGP 529.00 in approved credits consists of EGP 366.00 applied and EGP 163.00 available for later application to the same customers' eligible invoices. Recorded receipts of EGP 50,921.00 consist of EGP 30,011.00 allocated and EGP 20,910.00 unapplied. Issued receivables are EGP 109,723.00.

December Dashboard revenue uses EGP 25,922.00 of invoice headers. BI and the Assistant report EGP 25,631.00 net after EGP 291.00 in approved credits. The Profitability page covers EGP 22,140.00 of recorded invoice lines and discloses the EGP 3,782.00 header difference. BI withholds company-wide contribution when unmatched header amounts lack cost evidence.

## AI mock and real mode

The demo defaults to Mock AI. The launcher honors an explicitly configured real mode and uses the same internal token for Java and Python.

Local configuration template:

`D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority\AI-Service\.env.example`

Owner local file:

`D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority\AI-Service\.env`

Required variables:

```dotenv
AI_MOCK_MODE=true
ANTHROPIC_API_KEY=
ANTHROPIC_MODEL=
AI_SERVICE_TOKEN=
AI_REQUEST_TIMEOUT_SECONDS=30
AI_MAX_OUTPUT_TOKENS=1200
AI_MAX_RESPONSE_CHARS=12000
```

Real mode requires a separate owner authorization:

```dotenv
AI_MOCK_MODE=false
ANTHROPIC_API_KEY=authorized_key
ANTHROPIC_MODEL=approved_model_id
AI_SERVICE_TOKEN=random_same_value_as_Backend
```

Windows verification:

```bat
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority\AI-Service"
call .\preflight_ai_config.cmd
```

No key or token is printed by the preflight.

## Screenshots

Genuine headless-Chrome captures are under:

`artifacts/academic-demo/screenshots`

- `01-login.png`
- `02-dashboard.png`
- `03-business-intelligence.png`
- `04-operations-research.png`
- `05-assistant.png`
- `08-dashboard-december.png`
- `09-business-intelligence-december.png`
- `10-profitability-december.png`
- `11-stock-health.png`
- `12-stock-transfers.png`
- `13-sales-order-states.png`
- `14-assistant-enriched.png`

## Database backup

Set the database password only through the ignored runtime configuration. Do not copy the password into documentation or commands that may be recorded.

Create a backup:

```bat
mkdir "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority\artifacts\academic-demo\backups" 2>NUL
"D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority\artifacts\academic-priority\dependencies\pg16\pgsql\bin\pg_dump.exe" -h 127.0.0.1 -p 55492 -U academic_demo -F c -f "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority\artifacts\academic-demo\backups\academic_demo.backup" academic_demo
```

Restore is an explicit recovery action. Stop the demo, start PostgreSQL, restore into a verified new database or a separately approved disposable copy, and never restore into the operational database.

## Troubleshooting

- Backend not ready: inspect `artifacts/academic-demo/logs/backend.log`.
- PostgreSQL not ready: inspect `artifacts/academic-demo/logs/postgres.log`.
- AI not ready: inspect `artifacts/academic-demo/logs/ai.log`.
- Frontend not ready: inspect `artifacts/academic-demo/logs/frontend.log`.
- Seed did not run: inspect `artifacts/academic-demo/logs/seed.log`.
- OTP code is visible in the login response/screen only in Mock mode.
- If port 55492, 18892, 15892 or 18092 is occupied by an unrelated service, do not kill it; move or stop it only with owner approval.

## Known limitations

- The persistent presentation build displays the earlier Demand Forecasting status page. A functional forecasting workspace is available on the separate verified restore, with its own build and preview. [Demand Forecasting checkpoint](docs/DEMAND_FORECASTING_CHECKPOINT.md)
- The Assistant supports bounded English and Arabic questions. Real Anthropic connectivity awaits a separately authorized live test.
- Historical synthetic records include invoice-header discrepancies, legacy payment chronology gaps and incomplete delivery-proof evidence. Use the verified disposable transaction to demonstrate the full workflow.
- Delivery is represented by supported plans and stops; Phase D custody/fleet work remains isolated.
- Historical period filters should be used for old synthetic sales.
- The assistant uses supported aggregate/snapshot queries and does not expose direct database tools.
