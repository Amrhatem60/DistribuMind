# DistribuMind Phase 2.1 handover

Phase 2.1 stabilizes dashboard reports, assistant requests, record authorization, data preservation and verification. No project database migration, commit, push, or paid Claude request was performed.

The recovery review on 2026-12-08 found the final implementation and test records intact. It reconciled the retained build and test evidence and completed the remaining handover instructions. The [acceptance matrix](DISTRIBUMIND_PHASE2_1_TEST_MATRIX.md) identifies the tested operations and open checks for each of the 22 ERP modules.

## Audit findings and resolution

| Audit finding | Status | Resolution |
| --- | --- | --- |
| Stale dashboard KPIs, charts and AI summaries | **FULLY IMPLEMENTED AND VERIFIED** | The period/revision keys the report subtree, and requests cancel independently. Node and Chrome tests cover delayed failures, rapid filters, empty data and recovery. |
| Duplicate assistant messages and replies | **FULLY IMPLEMENTED AND VERIFIED** | UUID replay, owner-scoped retry and attempt leases. Chrome recovered a failed request through real mock FastAPI and showed one question and one reply. |
| Deletion bypasses rate limits | **FULLY IMPLEMENTED AND VERIFIED** | Persistent usage events live outside conversations. PostgreSQL tests cover deletion, expiry, concurrency, multiple conversations and different owners. |
| Long provider calls hold DB resources | **FULLY IMPLEMENTED AND VERIFIED** | Separate claim and finalization transactions. Tests prove provider work has no active transaction and that rename, deletion and an ERP query proceed during a blocked call. Scenario explanation also releases its read transaction before calling the provider. |
| Delivery role and record isolation | **FULLY IMPLEMENTED AND VERIFIED** | Explicit coordinator role, no grants to existing users, and SQL assignment scope for driver reads. Driver stop changes check assignment. The independent peer received 404 for the other driver's record. |
| Wider authentication and authorization | **PARTIALLY IMPLEMENTED** | Added registration throttling. Separate account checks cover refresh rotation, replay denial, deactivation and reinstatement. Browser JWT storage and exhaustive role-by-record acceptance remain open. |
| Historical data preservation | **FULLY IMPLEMENTED AND VERIFIED** | A populated, sanitized V23 database was compared through V24 and V28. Original rows, relationships, balances, allocations, deliveries and scenario results matched. Fresh Hibernate validation succeeded. |
| Existing module workflows | **PARTIALLY IMPLEMENTED** | Added current-build role and operation checks and audited receipt/transfer actions. The ERP matrix shows remaining browser, workflow and permission cases. |
| Receipt reversal, pick/pack, route replanning | **PARTIALLY IMPLEMENTED** | Audited inventory corrections, fulfilment and failed-stop handling exist. A receipt-level correction with weighted-average and PO effects, distinct inventory pick/pack states, and failed-route replanning lack approved rules. |
| Reporting coverage | **PARTIALLY IMPLEMENTED** | Added ID-stable rankings, receipt value, stock and transfer activity, invoice composition, allocation history and stop outcomes. Observed series fill zero-activity dates. Fleet availability and historical utilization lack source data. |
| Shared UI and accessibility | **PARTIALLY IMPLEMENTED** | Shared dismissible success feedback, field validation, chart tables and responsive checks. Full focus, keyboard, contrast, module state and cross-browser acceptance remain open. |
| Assistant provenance and grounding | **PARTIALLY IMPLEMENTED** | Labels distinguish simulated, Claude, local and unknown sources. Metric cards remain authoritative. Motion honors reduced-motion. Context remains bounded to current subjects and the latest question, with no streamed output. |
| Standalone AI paths | **FULLY IMPLEMENTED AND VERIFIED** in local/mock mode | KPI summary, demand insight and scenario explanation passed authorization, populated-data, outage and mock recovery API checks. Empty demand produces a local explanation. |
| Delivery queries, demand payload and performance | **PARTIALLY IMPLEMENTED** | Delivery list uses bounded plan and stop queries. Including driver directory, a nonempty page uses three read queries independent of page length. Demand explanations send at most 40 rows, and shared search debounces and cancels. No production throughput benchmark was run. |
| Browser reproducibility and documentation | **PARTIALLY IMPLEMENTED** | Repository-owned guarded fixtures and browser harness, synchronized contracts and CMD instructions. Remaining verification is identified separately from historical evidence. |
| Original design files, geographic routing, live Claude and production deployment | **BLOCKED BY EXTERNAL REQUIREMENTS** | The existing identity and approved schematic remain. Live provider verification needs an authorized key and model. Geographic routing needs approved data and provider. Production needs owner decisions about deployment and retention. |

## Modified areas and migrations

- Frontend changes are in dashboard request state, Recharts, chat, shared workspace components, account forms, role navigation, delivery pagination and module payment history.
- Spring changes cover assistant lifecycle and quotas, auth throttle, delivery and sales scope, analytics, finance allocations, procurement and transfer audit, and scenario provider handling. FastAPI changes add explicit output provenance.
- V25 creates assistant requests and usage events. V26 adds the coordinator role and driver-list index. V27 adds registration rate windows. V28 adds nullable explanation provenance. Older unlabeled responses remain historically unknown where provenance cannot be recovered.
- The verification harness and dataset are under `verification/phase21`. API contracts, RBAC, metrics, setup and progress records were synchronized. The full Git diff also contains the earlier uncommitted Phase 2 work.

## Decisions and assumptions

- The approved coordinator role is assigned explicitly by an administrator. Drivers retain their assignments and can update only assigned stops. Global roles leave room for a later approved territory or warehouse scope.
- The current JWT contract is preserved. HttpOnly refresh cookies would need CSRF, origin and deployment review. The registration limit uses the connection peer with a hashed key and ignores caller-supplied forwarding headers. A deployment behind a trusted reverse proxy needs an explicit proxy and rate policy.
- Accepted receipt value uses posted accepted quantity times the PO unit cost. Invoice composition reflects current allocations and credits against invoices issued in the selected period. Movement counts preserve unlike units. Delivery completion divides delivered stops by the reported eligible dispatched/completed-plan stops, including pending and failed stops in the denominator.
- Actual provider retries consume quota. Transport replays do not. Old usage events are pruned separately from conversation history.
- Receipt reversal costing, optional pick/pack stages, post-failure route replanning, fleet availability and long-term deployment/retention decisions remain to be approved.

## Updated Phase 2 acceptance score

The same 22 equally weighted criteria and the recovery audit’s scale apply. **19.50 of 22, approximately 89%**, compared with 18.25 of 22 before Phase 2.1.

| Score and classification | Original criteria |
| --- | --- |
| 14 × 1 · **FULLY IMPLEMENTED AND VERIFIED** | 1 Welcome, 2 Login, 3 Registration, 5 Real-data charts, 9 Map fallback, 11 Conversation ownership/history, 12 Spring/FastAPI, 14 Mock labeling, 15 No mock ERP records, 16 Rehearsed data preservation, 17 Light identity, 19 Automated suites/build, 20 Representative browser operations, 22 Limitations disclosed |
| 6 × 0.75 · **IMPLEMENTED BUT NOT FULLY VERIFIED** | 4 Security breadth, 8 Delivery and fleet views, 10 Assistant experience, 13 Claude configuration, 18 Responsive/accessibility breadth, 21 Documentation and startup verification |
| 2 × 0.5 · **PARTIALLY IMPLEMENTED** | 6 Historical design recovery, 7 Full 22-module functional sign-off |

The score concerns the original acceptance criteria. Full streaming, geographic routing and live Claude are tracked separately.

**Local demo:** ready using mock AI and the schematic. **Phase 3 development:** suitable as a baseline once the owner approves Phase 3. **Production:** pending fuller role/workflow and accessibility acceptance, approved deployment, and live provider verification if required. Phase 3 was not started.

## Startup and evidence

Final checks passed: 36 Maven tests, 40 Python tests, six Node tests, ESLint, the production frontend build, fresh Flyway/Hibernate startup, and all six groups in the repository API and Chrome suite. The final suites recorded no failures or skipped cases. Earlier runs exposed a response-contract test that needed the additive provenance field and a browser fixture request that needed an explicit confirmation body. Both were corrected and passed on rerun.

### Start locally in Windows CMD

Open three CMD windows at the repository root. The commands assume Docker Desktop, Java 17+, Maven, Node.js and Python are installed. Prepare each `.env` before starting its service. Preserve existing secret values. The complete configuration is in the linked guide.

**Backend**

```bat
cd Backend
if not exist .env copy .env.example .env
notepad .env
docker compose ps
docker compose up -d postgres
mvn spring-boot:run "-Dspring-boot.run.arguments=--spring.config.import=optional:file:.env[.properties]"
```

Use the Compose start command when creating or starting the intended local service. If the project PostgreSQL container is already running, skip that line. Set `DB_URL` to the published port for that instance and retain its database name and credentials. Spring applies pending migrations through V28 to the configured database when it starts. For acceptance tests, use the isolated verification setup linked below.

**FastAPI**

```bat
cd AI-Service
if not exist .env copy .env.example .env
notepad .env
if not exist .venv\Scripts\python.exe py -m venv .venv
.venv\Scripts\python.exe -m pip install -r requirements.txt
set "DEBUG="
.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Use `AI_MOCK_MODE=true` for local verification and match `AI_SERVICE_TOKEN` to the Backend configuration.

**Frontend**

```bat
cd Frontend
if not exist .env copy .env.example .env
npm ci
npm run dev -- --port 5173 --strictPort
```

Open `http://localhost:5173`. Check Spring and FastAPI with `curl.exe -f http://localhost:8080/actuator/health` and `curl.exe -f http://127.0.0.1:8000/ready`. When changing ports, align the frontend API origin, Spring CORS and Spring's AI service URL. Sign in as Admin or Manager for assistant access. An administrator must explicitly assign Delivery Coordinator to the approved accounts that need it.

### Recommended manual acceptance scenarios

These supplement the automated results. Use a disposable database for writes.

| Area | Manual scenario and expected result |
| --- | --- |
| Dashboard period and errors | Change the range while a report and KPI explanation are loading. Exercise a failed request and an empty period. Existing numbers or prose must clear, failure and empty states must be distinct, and refresh must show the selected period's data. |
| Assistant recovery and feedback | Start in mock mode. With the provider temporarily unavailable, submit a question, reload the conversation, restore the provider and retry. Expect a single saved question and reply, a simulation label and separate metric cards. Navigate and use the retry control by keyboard at mobile width. |
| Delivery and identity | Use separate coordinator, driver, peer driver and administrator accounts. Assign a fixture stop, check driver list and direct-record access, record a stop outcome, and verify audit and deactivation behavior. |
| Inventory and finance | Receive a partially accepted order, transfer stock, issue part of a sale, post an invoice, allocate a partial payment and return an invoiced item. Compare stock quantities, the outstanding invoice balance, the approved credit and audit entries. Review the same transaction across Warehouse and Finance screens. |
| Master data and accessibility | Exercise product, supplier, category and user changes in the browser. At tablet and mobile widths, check permission and validation feedback, focus order and restoration, dialog dismissal, chart data tables and reduced motion. |
| Preparation for a database upgrade | Run the repository upgrade test on a sanitized disposable V23 fixture before a planned rollout. Review role assignments and record comparisons. |

### Remaining risks and prioritized recommendations

1. **Release permissions and deployment.** Audit actual role assignments, keep the AI endpoint private, agree on reverse-proxy handling for public registration limits, and review browser session storage and retention before production.
2. **Operational policy.** Obtain approval for receipt-specific reversal costing and PO consequences, distinct pick/pack inventory states, and failed-route replanning before implementing those transitions.
3. **Acceptance depth.** Perform the manual workflows above and complete the remaining checks in the 22-module matrix. Prioritize invoice/stock integrity, mixed returns, unusual role combinations, and keyboard and screen-reader coverage.
4. **Scale and providers.** Measure large-dataset query and UI behavior against an isolated representative installation. Verify live Claude only with an authorized key, model and approval. Keep the schematic while the verified geographic data and mapping decision are pending.

- [Windows CMD application startup and Claude configuration](DISTRIBUMIND_AI_INTEGRATION_GUIDE.md)
- [Windows CMD isolated verification setup](verification/phase21/README.md)
- [Automated, API, Chrome and module test matrix](DISTRIBUMIND_PHASE2_1_TEST_MATRIX.md)
- [Remediation checklist](DISTRIBUMIND_PHASE2_1_REMEDIATION_PLAN.md) and [latest progress](DISTRIBUMIND_PHASE2_1_PROGRESS.md)
