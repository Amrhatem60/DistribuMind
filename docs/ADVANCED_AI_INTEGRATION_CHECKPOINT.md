# Advanced AI Integration checkpoint

The implementation extends the accepted ERP, BI, authorization, OR, What-If and invoice baseline. Java resolves one bounded intent per English or Arabic question. It validates role, period and supported warehouse, SKU and customer codes before querying. Python receives a canonical intent, period and up to twelve minimized numerical facts over the existing authenticated interface. Raw prompts, conversation history, ERP identifiers and record names stay in Java. The application displays exact figures alongside the explanation, source, period and scope.

## Business coverage

| Query | Data and controls |
|---|---|
| Dashboard and sales | Dashboard record counts, net invoiced sales, recorded COGS and gross contribution. BI supports warehouse, product, customer and date filters, and product and customer rankings. |
| Inventory and procurement | Physical, reserved and available quantities, threshold alerts, product availability by warehouse, carrying values, net receipts and open commitments. Purchase commitments and cash remain distinct. |
| Receivables, cash and delivery | Current AR, overdue balances, aging, scoped customer balances and credit exposure, recorded payments and allocation status, verified delivery and pending/failed stop counts. |
| Finance and OR | Existing PV, contribution and early-payment calculators. The labeled synthetic transportation question executes the existing solver and compares its verified result to the feasible baseline. |
| What-If | The current Manager's latest owned calculated scenario, with recorded baseline and proposed results. |

Manager and Super Admin can retrieve authorized oversight data. Ordinary Admin retains limited dashboard and operations summaries and advisory calculations. A protected conversation stays protected after a role change. Finance-only and warehouse operational accounts retain the previous Assistant eligibility restrictions and use the existing ERP workspaces. Forecasting remains postponed. Invoice or sales-order lookup, unrestricted entity matching, retrieval of company OR results, additional OR models, treasury and unsupported historical ratios are outside this slice.

## Windows CMD verification and isolated preview

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
python -B verification\academic_priority\ai_acceptance.py --fresh --alternate-ports
python -B verification\academic_priority\ai_acceptance.py --preview --fresh --alternate-ports
```

Run the two commands independently. The second starts a temporary verification preview at http://127.0.0.1:15890/login. Sign in with the displayed Mock OTP for `or-manager@example.test`, `phase-e-super@example.test` or `phase-e-admin@example.test`. The isolated AI service binds to 127.0.0.1:18090. Its copied app has no owner dotenv, uses the same generated service token as Java and runs Mock AI. The build pointer is `artifacts/academic-priority/ai-build.txt`, and its alternate Vite output uses Java on port 18890.

## Real mode and Copilot handover

Use the ignored `AI-Service/.env` with `AI_MOCK_MODE=false`, an authorized `ANTHROPIC_API_KEY`, an account-approved `ANTHROPIC_MODEL`, and an `AI_SERVICE_TOKEN`. Launch Java with the same token and `AI_SERVICE_BASE_URL=http://127.0.0.1:18090`. Keep Python's provider timeout below Java's read timeout. Run the existing preflight and check `/ready` for configuration readiness. A separate owner-approved request is required to prove live connectivity.

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority\AI-Service"
call preflight_ai_config.cmd
python -B -m uvicorn app.main:app --host 127.0.0.1 --port 18090
```

Copilot's persistent demo can reuse the same internal service contract in Mock mode. Seed real ERP tables with synthetic sales, fulfilment costs, credits, allocations, stock, procurement, deliveries and a manager-owned calculated scenario. The transportation reference runs from fixed synthetic inputs through the solver and needs no database seed. Keep local credentials out of the launcher output.

## Verification status

The isolated Assistant run passed against fresh V46, authenticated Mock FastAPI and Chrome. It verified Manager and Super Admin oversight, plain Admin financial denial, warehouse-role denial, conversation ownership, scope validation, rejected tool and identity fields, role revocation, and read-only ERP fingerprints. Chrome verified the scoped profitability and transportation answers, Mock AI badges and a mobile viewport.

The native Assistant PostgreSQL suite passed all 8 tests. The backend package passed 35 unit tests. ESLint, the frontend production build and 12 frontend tests passed. All 33 selected Python tests passed, including a stubbed Claude response, the configured model and provider request shape, readiness, missing credentials, timeouts, provider failure and service-token checks. No live provider request or migration change occurred.

The synthetic fixtures verified net sales of EGP 900, recorded COGS of EGP 540, contribution of EGP 360 and outstanding AR of EGP 650. The English and Arabic PV questions returned EGP 89,442.72. Discounted contribution was −EGP 557.28. Verified transportation cost was EGP 3,100 against the EGP 6,000 baseline, a saving of EGP 2,900. The saved What-If fixture returned its EGP 100 baseline and EGP 150 proposal.

Integrated results and browser screenshots are in `artifacts/academic-priority/bi-verify-b36a3284a1`. The native regression is in `artifacts/academic-priority/bi-verify-a49cfa4e86`. The build is `artifacts/academic-priority/ai-build-fd134791`. The FastAPI application disables native telemetry to avoid an installed OpenTelemetry API incompatibility while retaining the service's existing request logging.

## Changed files

| Area | Paths |
|---|---|
| Assistant backend | `Backend/src/main/java/com/distribumind/modules/assistant/AssistantController.java`, `AssistantService.java`, `AssistantQuestion.java`, `AssistantQueries.java` in the same directory |
| BI and internal client | `Backend/src/main/java/com/distribumind/modules/analytics/application/service/BusinessIntelligence.java`, `SalesIntelligence.java` in the same directory, `Backend/src/main/java/com/distribumind/shared/integration/AiServiceClient.java` |
| Python service | `AI-Service/app/config.py`, `AI-Service/app/main.py`, `AI-Service/app/security.py`, `AI-Service/app/routers/assistant.py`, `AI-Service/app/services/claude_client.py`, `AI-Service/README.md` |
| UI | `Frontend/src/features/assistant/AssistantPage.jsx` |
| Tests and runner | `Backend/src/test/java/com/distribumind/modules/assistant/AssistantPostgresIntegrationTest.java`, `AI-Service/test_assistant_contract.py`, `verification/academic_priority/or_workspace.py`, `verification/academic_priority/ai_acceptance.py` |
| Documentation | `docs/ADVANCED_AI_INTEGRATION_CHECKPOINT.md`, `DISTRIBUMIND_ACADEMIC_RELEASE_ROADMAP.md` |
