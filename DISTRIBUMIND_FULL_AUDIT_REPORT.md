# DistribuMind Full Project Audit Report

**Audit type:** Phase 1, read-only source audit  
**Audit date:** 2026-12-06  
**Scope:** Repository source, configuration examples, migrations, tests, and project documentation. No source files, settings, dependencies, databases, or generated artifacts were changed. No paid AI requests were made.

## 1. Executive summary

DistribuMind is an academic ERP prototype with three distinct applications: a React/Vite demonstration frontend, a Spring Boot modular backend, and a FastAPI AI explanation service. PostgreSQL is the backend’s intended system of record; Flyway contains 13 migrations. The backend implements a meaningful subset of catalog, supplier, customer, procurement, warehouse, inventory, planning, analytics, and identity capabilities.

The frontend is not integrated with that backend. Every module screen reads local mock data and saves new rows only to component state and localStorage. Its login accepts fixed demo credentials and stores a non-JWT token. The API client is present but unused by screens, points to `/api` by default while backend business routes use `/api/v1`, and would send that demo token as a bearer token. Thus frontend behavior is a UI demo, not a working ERP client.

AI has real provider-client and mock-mode implementations, input schemas, prompts, and three endpoints. Spring calls AI only from scenario explanation. Scenario execution itself does not calculate or store comparison results, so AI receives scenario metadata and raw inputs rather than the baseline/proposed results its prompt expects. KPI and demand AI methods have no callers; the AI UI is absent. The service defaults to mock mode and has no authentication on its HTTP endpoints, so deployment must keep it isolated as its documentation requires.

**Issue counts in this report:** Critical 0; High 3; Medium 6; Low 3; Info 3. Counts include confirmed product blockers and clearly marked conditional risks; they are not a substitute for runtime test results.

## 2. Project structure and technology stack

- `Frontend/`: React 18, React Router 6, Vite 6, Recharts, Tailwind CSS. Main entry `src/main.jsx`; route definitions `src/app/App.jsx`; shell `src/app/Shell.jsx`; module and dashboard screens under `src/features/`; API/auth helpers under `src/services/`; demo records under `src/data/`.
- `Backend/`: Java 17, Spring Boot 3.4.2, Spring MVC, Spring Data JPA, Spring Security, Hibernate, PostgreSQL, Flyway, JWT (JJWT), springdoc, JUnit/Mockito/Testcontainers. Code is under `src/main/java/com/distribumind/`, generally organized by module and presentation/application/domain/infrastructure layers. SQL migrations are `src/main/resources/db/migration/V1` through `V13`. Tests live under `src/test/java`.
- `AI-Service/`: Python 3.12 container, FastAPI, Pydantic Settings, Anthropic client. `app/main.py` installs health/readiness and AI routes; `app/routers/`, `app/schemas/`, and `app/services/` hold API contracts, validation, prompts, and provider logic. Five Python test files are present.
- `docs/`: project context, architecture, API catalog, database design/ERDs, decisions, roadmap, team and test documentation, plus PDF source material. `.github/` and `.vscode/` contain repository/editor configuration.
- Generated/dependency directories exist: `Frontend/node_modules`, `Backend/target`, `AI-Service/.venv`, `AI-Service/__pycache__`, and `.git`. These were excluded from source review. Local `.env` files exist in `Backend/` and `AI-Service/`; their contents were not read or reported. `.gitignore` excludes environment files and generated/dependency directories.

Top-level `README.md` describes intended architecture: browser → Spring `/api/v1`; Spring alone owns PostgreSQL; Spring calls a stateless AI explanation service. Documentation explicitly labels several architecture choices as proposed/pending, so intended design should not be mistaken for deployed architecture.

## 3. Architecture and data flow

**Intended:** React → authenticated Spring REST API → PostgreSQL. Spring prepares business metrics and calls FastAPI; FastAPI sends prompts to Anthropic (or returns a mock explanation), then Spring returns the result. The AI service has no database code. This boundary is sensible and prompts prohibit treating AI as the calculation or decision authority.

**Observed:** The frontend does not implement the intended flow: `ModulePage.jsx` initializes from `mockData` and its save handler only updates React state/localStorage. `Dashboard.jsx` uses constants. `apiRequest` has no screen callers. The backend and AI service can communicate in code, but only the scenario path invokes the AI client. No deployment compose file was found that launches the entire three-service stack; Backend’s Compose file defines PostgreSQL only and AI-Service has a standalone Dockerfile.

## 4. Frontend analysis

Routes cover dashboard and 22 ERP module paths (`Frontend/src/app/App.jsx`). The route guard checks only whether any localStorage value exists. Navigation, mobile sidebar layout and search are implemented. The screen styling includes responsive breakpoints. There is no frontend role/permission enforcement (acceptable only as a convenience layer; backend must enforce access).

All module screens share a generic table and modal. Search works against currently loaded demo rows. Add saves arbitrary strings locally; there is no edit/delete, pagination (buttons disabled), functioning filter, export, or row action. Dashboard export/create-order/view-all/notification controls do not have handlers. KPI values, charts, alerts, user profile and date are hardcoded. The module descriptions imply business operations that are not implemented in the screen.

The frontend README itself calls authentication demo-only and says mock data must be replaced to connect the API. API base URL default is `http://localhost:8080/api`, whereas backend resources are rooted at `/api/v1`; the auth endpoint is `/auth/...`. Even correcting the prefix would not make demo credentials a backend JWT.

## 5. Backend analysis

Implemented controller families include auth/user administration; catalog units/categories/products; suppliers; customers; purchase orders and goods receipts; warehouses; inventory balances/movements/adjustments/transfers; reorder levels, low-stock and demand plans; scenarios; inventory analytics; and audit-event listing. Service and persistence code supports transactional goods receipt posting and inventory ledger/balance operations. Stock transfer posting uses a pessimistic row lock and a single transaction with ledger updates.

Sales orders, fulfilment, pricing operations, invoices, payments, delivery planning, returns, notifications, dashboard analytics, and role CRUD have schema/documentation/UI references but no corresponding REST modules/controllers in the inspected source. User administration exists; role management endpoints do not. API errors are handled centrally for application exceptions, but validation and unexpected exceptions should be checked against a consistent production response contract.

## 6. Database analysis

PostgreSQL is configured as the only database and Spring JPA uses `ddl-auto: validate`; Flyway owns schema creation. Migrations establish catalog, suppliers/procurement/receiving, warehouses, balances/stock movements/transfers, reorder levels, identity/RBAC/audit/notifications, and later sales/finance/delivery/returns/scenario tables, followed by inventory costing/integrity and registration/profile changes. Constraints include foreign keys, checks, unique keys and indexes; inventory has a movement ledger plus balance projection.

The database is ahead of the API implementation: V11 creates sales/finance/delivery/returns structures without matching service/controller modules in this repository. No data-integrity verification against a live database was performed. Migration SQL was read but never run. Backend README still describes migrations as V1–V8 and warns about shared version ownership, although V9–V13 are present; update documentation as part of future implementation planning. README’s top-level source-PDF link points to `docs/project-documentation.pdf`, which is absent from the discovered file list; the actual PDF names differ.

Potential data integrity concern: scenario `created_by` is nullable and the service constructs scenarios with null, so ownership/audit attribution is not recorded in the current create flow. Stock ledger and balance invariants appear to be application-managed; database checks prevent negative balances but no live reconciliation was attempted.

## 7. AI architecture and integration

Implemented AI features: scenario explanation, KPI summary, and demand insights endpoints; Anthropic async client; bounded token/response configuration; mock responses; English/Arabic prompts; JSON-only business payload; Pydantic extra-field rejection, 100 KB limit, NaN rejection, and key-name checks for obvious personal data. Health/readiness endpoints and request-ID logging exist. No real provider request was made.

Integration status:
- Scenario: Spring calls `/ai/explain-scenario` and stores an optional returned summary. However, `ScenarioService.run` only sets status to `RUN`; there is no scenario calculation engine. `explain` sends scenario metadata and inputs, not baseline/proposed metrics, deltas, or results. This conflicts with the AI prompt and API contract and can produce an explanation unsupported by computed evidence.
- KPI: AI endpoint/client/prompt exist, but `summarizeKpis` has no callers and no dashboard KPI backend endpoint was found.
- Demand: AI endpoint/client/prompt exist, but `demandInsights` has no callers. Planning exposes raw demand rows only. Demand calculation uses ISSUE_OUT movements as an explicitly labelled proxy, not confirmed sales.
- Frontend: no AI UI or API call exists.
- Provider: `.env.example` leaves provider key/model empty and mock mode enabled by default. Provider mode requires credentials. No billing call was made.

The PII validator rejects sensitive *field names*, not sensitive values placed under other keys; it is a useful guard but not proof that arbitrary payloads contain no personal data. FastAPI AI POST routes have no authentication in this application. That is acceptable only when network isolation/service authentication is enforced externally; the AI contract says internal network but the available Compose configuration does not establish a complete private deployment.

## 8. Frontend/backend/AI integration matrix

| Feature | UI | Backend/API + DB | AI | Status and evidence |
|---|---|---|---|---|
| Login/session | Demo form | JWT auth, refresh, logout, `/me` | — | PARTIALLY IMPLEMENTED; UI bypasses backend and uses fixed token |
| Dashboard/KPIs | Hardcoded chart/cards | No dashboard KPI endpoint | KPI endpoint/client only | FRONTEND ONLY for dashboard; AI disconnected |
| Products/categories/units | Mock tables/local add | CRUD APIs and SQL schema | — | PARTIALLY IMPLEMENTED; backend exists, UI disconnected |
| Suppliers/customers/warehouses | Mock tables/local add | APIs and persistence | — | PARTIALLY IMPLEMENTED; UI disconnected |
| Purchase orders/receipts | Mock tables/local add | APIs, posting workflow, persistence | — | PARTIALLY IMPLEMENTED; UI disconnected |
| Inventory/transfers/reorder | Mock tables/local add | Ledger, balances, APIs | — | PARTIALLY IMPLEMENTED; UI disconnected |
| Demand planning | Mock table | Demand plan API (ISSUE_OUT proxy) | Endpoint/client but no caller | PARTIALLY IMPLEMENTED; no AI or UI connection |
| Scenarios/What-If | Mock table | Create/get/run/explain; no calculations | Scenario explanation called with inputs only | PARTIALLY IMPLEMENTED; results/calculation absent |
| Sales orders/pricing/fulfilment | Mock tables | Schema only; no matching controllers/services | — | FRONTEND ONLY against current backend |
| Invoices/payments/credit | Mock tables | Schema only; no matching controllers/services | — | FRONTEND ONLY against current backend |
| Delivery/vehicles/returns | Mock tables | Schema only; no matching controllers/services | — | FRONTEND ONLY against current backend |
| Users/roles/audit | Mock tables | User APIs/admin; audit list; no role CRUD | — | PARTIALLY IMPLEMENTED; UI disconnected; roles UI is placeholder |
| Profitability | Mock table | No profitability API found | KPI explanation generic only | FRONTEND ONLY |

No feature is marked COMPLETE because an end-to-end user journey could not be evidenced.

## 9. Findings

### AUD-01 — High — Frontend/backend authentication and API are disconnected
**Files:** `Frontend/src/services/auth.js:1-5`, `Frontend/src/services/api.js:1-10`, `Frontend/src/features/modules/ModulePage.jsx:55-58`, `Backend/src/main/java/com/distribumind/modules/auth/presentation/controller/AuthController.java:15-52`.  
**Evidence:** Fixed email/password and `demo-session` are accepted locally; API client defaults to `/api`; module rows come from mock data and save only locally. Backend requires signed JWTs and uses `/api/v1` business paths.  
**Impact:** The application cannot operate as a connected ERP and its frontend login is not a security boundary.  
**Recommendation:** Agree API base/path and DTOs, implement real login/token lifecycle and connect each screen to protected endpoints; keep server authorization authoritative.  
**Dependencies/risks:** Endpoint contracts, paging/error shape, role mapping and refresh-token handling.

### AUD-02 — High — Scenario “run” has no calculation; AI explanation lacks results
**Files:** `Backend/src/main/java/com/distribumind/modules/planning/application/service/ScenarioService.java:41-63`; `AI-Service/app/services/prompts.py` scenario instructions; `AI-Service/API_CONTRACT.md` Scenario Explanation.  
**Evidence:** `run()` only assigns `RUN`; `explain()` sends metadata and input map. Contract requires baseline/proposed metrics, deltas, assumptions and snapshot.  
**Impact:** What-If output is not computed, and generated text may imply impacts without supplied results.  
**Recommendation:** Define and implement deterministic scenario calculations and persisted result DTO first; pass those values to AI and explain only those.  
**Dependencies/risks:** Approved scenario types/formulas, baseline snapshot semantics, numeric validation and migration/API contract.

### AUD-03 — High (conditional deployment risk) — AI endpoints have no service authentication
**Files:** `AI-Service/app/main.py:190-230` (router inclusion); `AI-Service/app/routers/*.py`; `AI-Service/API_CONTRACT.md` Security and Deployment.  
**Evidence:** FastAPI includes POST routes without auth dependencies. Documentation relies on internal network isolation.  
**Impact:** If exposed beyond a trusted network, unauthenticated callers can consume provider resources and submit arbitrary content.  
**Recommendation:** Keep routes private and add service-to-service authentication before non-local deployment; use quotas/rate limits and provider-cost monitoring.  
**Dependencies/risks:** Deployment networking and secret distribution.

### AUD-04 — Medium — Most ERP screens are presentation-only placeholders
**Files:** `Frontend/src/features/modules/ModulePage.jsx:30-58`, `Frontend/src/data/mockData.js`, `Frontend/src/features/dashboard/Dashboard.jsx`.  
**Evidence:** Generic screen uses hardcoded column definitions and local records; dashboard constants; no API call sites. Several visible controls have no handlers.  
**Impact:** Users may mistake sample values and nonfunctional controls for live business state.  
**Recommendation:** Connect implemented backend modules and clearly label demo content until connected; implement or remove inactive controls.  
**Dependencies/risks:** Feature/API ownership and finalized contracts.

### AUD-05 — Medium — Sales, finance, delivery, returns and role APIs are schema/UI only
**Files:** `Backend/src/main/resources/db/migration/V11__sales_finance_delivery_returns_scenarios.sql`; `Frontend/src/app/App.jsx`; `docs/PROJECT_CONTEXT.md/api/rest-api-catalogue.md`.  
**Evidence:** Migrations and routes in UI/docs exist, but no corresponding backend controllers/services found for sales, invoice/payment, delivery/return, pricing, or role CRUD.  
**Impact:** Major planned ERP workflows cannot execute despite appearing in navigation and schema.  
**Recommendation:** Prioritize backend workflows and API contracts before connecting those screens.  
**Dependencies/risks:** Business rules, authorization matrix and transaction/idempotency design.

### AUD-06 — Medium — KPI/demand AI functions are disconnected
**Files:** `Backend/src/main/java/com/distribumind/shared/integration/AiServiceClient.java:32-42`; `Backend/src/main/java/com/distribumind/modules/planning/presentation/controller/PlanningController.java`; analytics controllers.  
**Evidence:** Client exposes `summarizeKpis` and `demandInsights`; source search found no call sites; no AI UI exists.  
**Impact:** Two advertised AI capabilities cannot be reached through the product.  
**Recommendation:** Add deliberate backend orchestration endpoints that supply validated aggregates and wire UI with loading/error/retry states.  
**Dependencies/risks:** KPI DTO and demand aggregation contract; no personal data in payloads.

### AUD-07 — Medium — PII checks can be bypassed by unrecognized field names
**Files:** `AI-Service/app/schemas/requests.py` (sensitive-field set and `find_sensitive_field`).  
**Evidence:** Validation compares normalized dictionary key names against a finite list; it does not inspect values or guarantee data classification. Scenario inputs are arbitrary maps.  
**Impact:** Personal details under an unlisted key can reach the LLM despite contract restrictions.  
**Recommendation:** Construct allowlisted, typed AI DTOs from backend aggregates; avoid forwarding arbitrary scenario input and add explicit data minimization.  
**Dependencies/risks:** Agree permitted fields and business-data schema.

### AUD-08 — Medium — Local UI state and demo records can misrepresent persistence
**Files:** `Frontend/src/data/store.js:1-2`; `Frontend/src/features/modules/ModulePage.jsx:55-58`; `Frontend/src/features/dashboard/Dashboard.jsx`.  
**Evidence:** Added values persist only in browser localStorage; dashboard values remain unrelated constants.  
**Impact:** Refresh behavior differs by page and changes are not shared with other users or the database.  
**Recommendation:** Replace demo persistence with server operations and refresh views from server responses; label seeded demo data.  
**Dependencies/risks:** Real API integration.

### AUD-09 — Medium — Profile image checks trust client MIME metadata
**Files:** `Backend/src/main/java/com/distribumind/modules/auth/application/service/AuthService.java:109-143`.  
**Evidence:** File type is selected from `MultipartFile.getContentType()` and bytes are copied directly; size is bounded but image signature/decoding is not checked.  
**Impact:** A crafted upload may not be a valid image despite the claimed type; storage also depends on writable local disk and is not durable across ephemeral deployments.  
**Recommendation:** Validate actual file contents, consider re-encoding images, and use managed durable storage with safe serving headers.  
**Dependencies/risks:** Storage/deployment choice and migration of existing URLs.

### AUD-10 — Low — API client assumes every successful response has JSON
**File:** `Frontend/src/services/api.js:6-8`.  
**Evidence:** Only 204 is special-cased; any other successful empty/non-JSON response calls `response.json()`.  
**Impact:** Valid empty responses or proxy errors can become parsing exceptions without clear user-facing context.  
**Recommendation:** Handle content type and empty bodies consistently with the agreed API contract.  
**Dependencies/risks:** Response envelope contract.

### AUD-11 — Low — API base path and project-documentation link are stale
**Files:** `Frontend/src/services/api.js:1`; `README.md` source-PDF link; `Backend/README.md` migration note.  
**Evidence:** Client defaults to `/api` while backend business controllers use `/api/v1`; README links to a missing `docs/project-documentation.pdf`; backend README says migrations V1–V8 while V9–V13 exist.  
**Impact:** Setup/document discovery is confusing and API calls will target incorrect paths if used as written.  
**Recommendation:** Synchronize docs/config with actual endpoints and filenames.  
**Dependencies/risks:** Confirm final API base convention.

### AUD-12 — Low — Dashboard content is fixed to sample values/date
**Files:** `Frontend/src/features/dashboard/Dashboard.jsx:3-5` and dashboard component.  
**Evidence:** KPI/chart/recent rows are module constants and heading uses a fixed date.  
**Impact:** Date-sensitive sample content quickly becomes misleading.  
**Recommendation:** Source values from a dashboard API; show an explicit demo label until available.  
**Dependencies/risks:** Dashboard endpoint and KPI definitions.

### AUD-13 — Info — Backend schema is ahead of service layer
**Files:** migrations V11–V13 and backend module tree.  
**Evidence:** Sales/finance/delivery/returns tables and profile/RBAC structures exist beyond implemented API modules.  
**Impact:** Schema alone can be mistaken for feature completion; later service work must honor existing constraints and version strategy.  
**Recommendation:** Track each schema object against an API/service owner and migration plan.

### AUD-14 — Info — Architecture and ownership decisions remain proposals
**Files:** `README.md`; `docs/PROJECT_CONTEXT.md/decisions/open-questions-and-approval.md`.  
**Evidence:** Docs mark modular monolith, JWT/deployment and integrations as proposed or pending.  
**Impact:** Teams may implement against unapproved assumptions.  
**Recommendation:** Record decisions before expanding cross-module APIs or deployment.

### AUD-15 — Info — Documentation paths/content need synchronization
**Files:** top-level README, backend README, docs tree.  
**Evidence:** The project guide references a PDF path not present and the migration range is stale; actual documentation includes differently named PDFs and a `PROJECT_CONTEXT.md` directory.  
**Impact:** New contributors may follow broken links or miss current design artifacts.  
**Recommendation:** Reconcile the index against the repository tree.

## 10. Security, performance and configuration summary

- **Confirmed positive controls:** BCrypt password hashing; JWT signing key minimum length enforced at startup; refresh tokens stored as hashes and rotated; role checks on many controllers; request validation annotations; parameterized SQL; PostgreSQL constraints; AI payload size and response limits; no AI key in frontend source; `.env` ignored by Git rules.
- **Security follow-up:** AI service auth/network isolation (AUD-03); typed/allowlisted AI payloads (AUD-07); validate image bytes (AUD-09); review public registration abuse controls and endpoint throttling before production. CSRF is disabled in Spring for stateless bearer-token use; this is only safe if browser authentication remains header-based and credentials are not moved into cookies without revisiting CSRF.
- **Configuration:** Backend requires a strong `JWT_SECRET`; datasource defaults include local development values but password env is required by actual runtime config; Postgres Compose requires `POSTGRES_PASSWORD`; AI mock mode defaults true; frontend’s configured API path needs `/api/v1` alignment. `.env.example` files were inspected; actual `.env` values were deliberately not read.
- **Performance:** No load testing was run. Generic `findAll` and list-returning endpoints may need pagination at scale; migration indexes cover common stock movement lookups. AI uses bounded request timeouts, but Spring gracefully converts AI client errors to `Optional.empty` with only a server log, so user-visible retry/status should be designed. No N+1 or query plan claim is made without runtime profiling.

## 11. Test results and commands

**Tests/builds were not run.** The supplied environment mounted the workspace read-only, while Maven/Python/browser checks may write to `Backend/target`, `.pytest_cache`, `__pycache__`, or `Frontend/dist`; the request forbids overwriting generated artifacts. No live database or paid provider calls were made. Existing tests were discovered but not executed:

- Python: `test_ai_contracts.py`, `test_ai_security.py`, `test_ai_service.py`, `test_error_handling.py`, `test_mock_explanation.py`.
- Java: catalog/customer/auth service tests; JWT filter test; PostgreSQL migration, inventory, receipt-concurrency, and AI client integration tests.
- Frontend: no test script is defined in `Frontend/package.json` (only dev/build/preview).

Read-only discovery commands used: `Get-ChildItem -Force`; `rg --files` with generated/dependency exclusions; targeted `Get-Content -LiteralPath` reads of source, configuration, migrations and docs; `rg -n` searches for endpoints, environment references, AI calls, TODOs and storage usage. Two exploratory commands returned errors without changing files: one referenced a nonexistent `Backend/application.yml` path and another contained a PowerShell quoting error; the correct application config was then read at `Backend/src/main/resources/application.yml`. A request to read `AI-Service/.gitignore` also confirmed that file is absent. No install, build, test, migration, database or external API command was executed.

## 12. Critical / important / minor priorities

- **Critical:** None confirmed from static inspection.
- **High:** AUD-01 connected authentication/API blocker; AUD-02 scenario calculation and unsupported AI explanation; AUD-03 AI service exposure risk if deployment is not private.
- **Medium:** AUD-04 to AUD-09, covering placeholder feature coverage, missing backend workflows, disconnected AI, AI data protection, mock persistence, and upload validation/storage.
- **Low:** AUD-10 to AUD-12.
- **Info:** AUD-13 to AUD-15.

## 13. Recommended implementation roadmap

### Phase 1: Critical bugs and blockers
1. Decide and document intended demo versus production mode; keep demo authentication clearly isolated.
2. Agree versioned REST base path, auth/token lifecycle, error and paging contracts (AUD-01, AUD-11).
3. Define scenario calculation rules and outputs before exposing Run/Explain as completed (AUD-02).

### Phase 2: Backend architecture and API fixes
1. Map planned endpoints to current controllers and assign ownership.
2. Implement missing sales, pricing, finance, delivery, return and role APIs in dependency order (AUD-05).
3. Ensure transactions, record scope, idempotency and error responses for state-changing workflows.

### Phase 3: Frontend/backend integration
1. Integrate login and session lifecycle, then catalog/master data.
2. Connect procurement/warehouse/inventory operations and show server loading/error/empty states.
3. Replace dashboard constants and local-only forms; implement real filters, paging and exports or remove inactive controls (AUD-04, AUD-08, AUD-12).

### Phase 4: AI integration and functionality
1. Complete deterministic scenario results first, then send result DTOs to AI (AUD-02).
2. Establish allowlisted KPI and demand payload schemas, connect backend orchestration and frontend retry/display (AUD-06, AUD-07).
3. Keep mock mode for development; verify provider mode only with approved credentials and cost limits.
4. Add network isolation/service authentication before shared deployment (AUD-03).

### Phase 5: Database consistency and optimization
1. Trace V11–V13 tables to implemented services, constraints and migration owners (AUD-13).
2. Add reconciliation and concurrency coverage for ledger/balance and financial allocations.
3. Profile query plans and paginate large collection endpoints before production.

### Phase 6: Security and performance
1. Validate/re-encode profile images and choose durable storage (AUD-09).
2. Review registration throttling, audit coverage, data scoping, AI retention and upload serving.
3. Run dependency vulnerability and load reviews in an environment where generated outputs are safe.

### Phase 7: Testing and production readiness
1. Run Python unit/contract/security tests and Java unit/integration tests against disposable PostgreSQL.
2. Add frontend component/integration tests and end-to-end flows for login, procurement, inventory, scenario and AI fallback.
3. Validate migrations from an empty database and supported prior versions; verify production CORS, secrets, HTTPS, health/readiness, logs and backups.
4. Reconcile all documentation links and deployment instructions (AUD-11, AUD-15).

