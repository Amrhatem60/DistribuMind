# Enhanced AI Assistant V2 checkpoint

## Recovery

On 18 December 2026, the priority worktree was still on `feature/academic-priority-features`. The interrupted turn had inspected source and existing evidence. Its attempted checkpoint was blocked by the exhausted automatic approval window, and no Assistant V2 implementation or verification artifacts existed. The source changes already visible in Git represented the previously accepted Assistant and Forecasting V2. Windows command execution recovered when the session resumed. The forecast preview listeners on 15890/18890/18090/55490 and 15894/18894/18094/55494 were identified by loopback port and process before starting V2.

## Capabilities

| Area | Previous | Enhanced |
|---|---|---|
| ERP | Dashboard, authorized aggregate sales, procurement, stock, BI, payments and finance | Exact sales-order, invoice, purchase-order and delivery-plan status, confirmed open-order counts, physical movement totals, supplier filtering, recorded invoice-line profitability, ranked product contribution and authorized receipt quantities |
| Forecasting | Historical issue summary and a postponed forecast response | Forecasting V2 parity, selected model, periods and quality, independent audit when available, available stock and advisory figures, bounded single-site shortage scan and owned follow-ups |
| OR | One verified transportation example | All five shared solver/EOQ demonstrations, structured objective/baseline/capacity rows and explicitly supplied typed OR solve bodies |
| What-If | Latest saved Manager result | Saved result plus read-only evaluation of supported price and larger-purchase assumptions, using the same calculator |
| Presentation | Chat with narrative and metric cards | Role-appropriate prompts, Arabic direction, structured status/table/chart payloads, authorized page links and retained history |

### Supported examples

- `Compare sales this month and last month` or `قارنلي أداء المبيعات الشهر ده بالشهر اللي فات.` compares the current reporting period with the prior calendar month. For a custom scope, use two ISO dates and explicit filters such as `product:DM-0008 warehouse:CAI`.
- `Which products generated the highest recorded contribution?` ranks the BI products when contribution is available. `Invoice-line profitability 2026-12-01 2026-12-14` gives invoice-line amounts, costs and the header difference through the existing Profitability service.
- `كام المخزون المتاح من المياه المعدنية في القاهرة؟`, `Summarize stock movements warehouse:CAI`, `Purchase order status po:FX2-APPROVED`, `Sales order status order:FX2-OPEN`, `Invoice status invoice:DM-INV-0002` and `Delivery plan status plan:PLAN-NUMBER`.
- `Forecast Mineral Water in Cairo over the next 30 days` resolves a product name and warehouse alias. `متوقع نحتاج كام وحدة من المياه المعدنية في القاهرة خلال الشهر الجاي؟` is the supported Arabic equivalent. If a name is ambiguous, use `product:SKU` or `warehouse:CODE`. Defaults are 90 completed Cairo days and a 30-day forecast. Ask for weekly aggregation or a 7-, 30- or 90-day horizon explicitly. `lead:3 service:90 ordering:100 holding:2` supplies assumptions where appropriate.
- `ليه التوقع ده ثقته ضعيفة؟` and `Why is safety stock unavailable?` reuse the immediately preceding forecast's inputs in the same owned conversation and rerun the authorized calculation. The explanation can be in another language. `Shortage scan warehouse:CAI` evaluates up to the first three active catalog products and reports skipped and unavailable coverage.
- `Explain the transportation demo`, `Explain the linear programming demo`, `Explain the warehouse allocation demo`, `Explain the resource allocation demo` and `Explain the EOQ demo`. `solve or {…}` accepts an explicit compact existing OR JSON body within the message limit, and the existing solver enforces its normal bounds. Supplied and synthetic runs are advisory.
- `Explain my latest What-If scenario` uses only the current Manager's latest calculated result. `What if price changes product:DM-0008 new-price:20 volume-change:-5` evaluates the product baseline with an explicit target price and volume assumption. Larger purchases take product, warehouse, `baseline-qty`, `baseline-unit-cost`, `new-qty` and `new-unit-cost`. A request to preserve contribution needs an explicit volume hypothesis with the current What-If rules. Rates, costs and quantities are never inferred from ambiguous phrases.
- Current receivables and aging, recorded receipts, allocated and unapplied payments, and existing TVM and early-payment questions remain supported. Applied/available credit-note balances require an explicit customer and a Finance grant in addition to Assistant oversight.

## Architecture, authorization and privacy

React renders structured, escaped fields from Spring. Java parses bilingual keywords, normalized digits, Cairo business periods, narrow filters and supported follow-ups. Entity searches bind values and reject ambiguous selectors. Record lookup resolves a typed number, then uses the existing secured read endpoint and service. Forecasting calls `ForecastService`, OR calls `OptimizationService`, and What-If calls the existing calculator or owned scenario service. Queries remain read-only for ERP transactions. PostgreSQL owns conversation state and authoritative evidence.

The existing Assistant route remains available to Admin, Manager and Super Admin. Manager-only access governs Forecasting and What-If. Enterprise record/report intents require Manager or Super Admin oversight and reuse their source workspace access. Ordinary Admin keeps limited dashboard, stock and procurement summaries and advisory calculations where already authorized. Standalone Finance, Purchasing, Sales Rep and Warehouse accounts use their existing source workspaces. A Finance grant additionally gates credit-note details. The history marker checks the current role set as well as ownership, and rechecks before finalizing the reply. Losing the role required for protected history denies subsequent reads. Follow-up inputs stay inside the owned conversation and are revalidated, including warehouse scope.

No migration was added. Existing message JSON keeps legacy metric arrays readable. V2 assistant reply envelopes can carry metrics, bounded structured views, and a private forecast follow-up selector. Raw messages, identifiers, ERP record names and conversation history remain in Java. FastAPI receives an allowlisted intent, anonymous approved metric labels, period and limited numerical measures over the existing internal token. Java bounds provider context to twelve measures. The forecast chart is truncated to recent history and the requested future window. Only application-approved same-site workspace links render in React.

The provider selects an explanation label from `SCOPE`, `COVERAGE` and `COMPARE` for grounded requests. The application supplies the associated bilingual text. Fabricated provider text, links, markup and numeric assertions are replaced by approved local explanations. Exact values and technical provenance come from the underlying engine. Forecast service failure produces an explicit unavailable result; authorized core reports still work. Provider outage uses a deterministic canonical fallback on enhanced paths. The ordinary Admin stock summary retains its established retry state when its provider is unavailable.

Mock mode remains the verified mode. Provider activation uses an ignored server-side `AI-Service/.env` with `AI_MOCK_MODE=false`, an authorized `ANTHROPIC_API_KEY`, `ANTHROPIC_MODEL`, and a matching `AI_SERVICE_TOKEN` for Spring and Python. The controlled provider contract does not establish live connectivity. A live check requires separate authorization.

## Windows CMD preview

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
python -B verification\academic_priority\assistant_v2_acceptance.py --fresh --preview
```

Open `http://127.0.0.1:15895/login`. Use the generated disposable Manager credentials in the printed `preview-login.txt` path. Open **DistribuMIND Ai Assistant** from the sidebar. The build pointer is `artifacts/academic-priority/assistant-v2-build.txt`. The isolated runtime uses PostgreSQL 55495, Spring 18895 and Python 18095. Chrome acceptance uses 19895. Ctrl+C stops the preview's own processes. Use `--fresh --regression` in place of `--fresh --preview` for acceptance and the guarded native PostgreSQL suite.

## Isolated acceptance · 18 December 2026

- **Java** passed 38 tests with zero failures or skips, including eight Assistant integration tests on a real disposable PostgreSQL cluster. The targeted suites also cover the bilingual parser, AI client, forecasting hybrid, optimization, Finance and aging. The Spring production package built successfully. [Java log](../artifacts/academic-priority/assistant-v2-815eb14f53/java-regression.log)
- **Python and frontend** passed 21 focused Python tests and 25 frontend tests. Python checks used mock or controlled Anthropic responses, covering malformed provider output and missing configuration. Frontend lint and the Vite production build passed. Vite retained its existing large-chunk warning on PDF code.
- **Numerical parity** matched Forecasting V2 for the stable fixture, including 295.71 expected recorded issues, 893 available units and 597.29 expected remaining units. Sparse and insufficient histories retained their explicit confidence states and unavailable values. All five OR examples matched the Java engine, including EGP 3,100 transportation cost and EGP 2,900 savings. A supplied infeasible scenario matched the direct solve status. The latest owned What-If result matched the direct response. The finance fixture returned EGP 14,838 recorded line contribution and EGP 47 available managed customer credits. [API evidence](../artifacts/academic-priority/assistant-v2-815eb14f53/assistant-v2-results.json)
- **Authorization and reliability** passed anonymous, Purchasing, ordinary Admin, conversation ownership, live Manager and Finance role revocation, prompt-injection and attempted mutation checks. Invalid request shapes were rejected. The ERP fingerprint remained unchanged during Assistant use. With Python stopped, the Assistant preserved the canonical finance result through its local fallback, showed explicit forecast unavailability and left the ERP dashboard available.
- **Authenticated Chrome** passed English Manager forecasting with a table, chart and authorized workspace link, an Arabic Manager question at 390 px with right-to-left display and a confidence warning, and ordinary Admin denial of invoice details. [Desktop forecast](../artifacts/academic-priority/assistant-v2-815eb14f53/manager-forecast-desktop.png) · [Arabic mobile](../artifacts/academic-priority/assistant-v2-815eb14f53/manager-arabic-mobile.png) · [Admin restriction](../artifacts/academic-priority/assistant-v2-815eb14f53/admin-restricted-desktop.png)
- **Preview command** started the final packaged app, served the login page, authenticated the generated Manager account and loaded its conversation list. The preview also rejected an incompatible invoice warehouse filter and an unknown warehouse. All Assistant V2 listeners closed after verification. Both previously running forecast previews retained their original listeners and process IDs. [Preview check](../artifacts/academic-priority/assistant-v2-33ed5b726b/preview-check.txt)

## Changed source files

- `AI-Service/app/routers/assistant.py`, `AI-Service/test_assistant_contract.py`
- `Backend/src/main/java/com/distribumind/modules/assistant/` — `AssistantAnalysis.java`, `AssistantDecisionSupport.java`, `AssistantQueries.java`, `AssistantQuestion.java`, `AssistantRecords.java`, `AssistantService.java`
- `Backend/src/test/java/com/distribumind/modules/assistant/` — `AssistantQuestionTest.java`, `AssistantPostgresIntegrationTest.java`
- `Backend/src/test/java/com/distribumind/shared/integration/DisposablePostgres.java`
- `Frontend/src/app/App.jsx`, `Frontend/src/features/assistant/AssistantPage.jsx`, `Frontend/src/features/assistant/assistantAnalysis.css`
- `verification/academic_priority/assistant_v2_acceptance.py`
- `docs/ENHANCED_AI_ASSISTANT_V2_CHECKPOINT.md`, `DISTRIBUMIND_ACADEMIC_RELEASE_ROADMAP.md`, `DISTRIBUMIND_ACADEMIC_PRIORITY_HANDOVER.md`

## Remaining limits

Assistant V2 uses supported English and Arabic intents and targeted follow-ups. Mixed-language answers can include English technical labels from the shared engines. A shortage scan checks at most three active products for one site. Individual results retain the underlying model's forecast intervals and assumptions, including unavailable metrics. Saved OR scenarios and a contribution-preserving volume search are outside the existing models. Live Anthropic checks and deployment to the persistent presentation demo remain separate approval gates.

