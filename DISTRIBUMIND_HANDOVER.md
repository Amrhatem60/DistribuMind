# DistribuMind Project Handover

For the newer stabilization changes and verification, see the [Phase 2.1 handover](DISTRIBUMIND_PHASE2_1_HANDOVER.md). The results here are historical.

**Updated:** 2026-12-07 (project/client date)  
**Purpose:** Resume implementation in another Codex account without repeating verified work or discarding existing changes.  
**Current state:** All 22 modules have an implemented slice. No ERP module is fully signed off against every documented requirement. The latest implementation checkpoint supersedes historical test and startup notes below.

Resume by verifying cross-role actions and record scope, starting with delivery coordinator and assigned-driver permissions, and the remaining master-data and profile flows. The tested migration target is V23 on disposable PostgreSQL. The existing project PostgreSQL database retains its original migration state. Use the current decisions and verification evidence before changing business rules. [Implementation checkpoint](DISTRIBUMIND_IMPLEMENTATION_PROGRESS.md) · [Decision register](DISTRIBUMIND_REQUIRED_DECISIONS.md)

## 1. Objectives and controlling requirements

DistribuMind is an AI-assisted ERP prototype for small and medium wholesale/distribution businesses. Intended architecture: React/Vite browser client → Spring Boot modular backend → PostgreSQL; Spring alone calls a stateless FastAPI explanation service. AI explains values calculated by ERP services; it must not calculate authoritative business results or change ERP records.

The 22 modules are Products, Categories, Suppliers, Customers, Warehouses, Purchase Orders, Goods Receipts, Inventory, Price Lists, Sales Orders, Fulfilment, Invoices, Payments, Delivery Plans, Vehicles, Returns, Demand Planning, Profitability, What-If Scenarios, Users, Roles, and Audit Log. Dashboard is an additional route.

The implementation request requires a frontend/backend/database/AI coverage map; real JWT authentication and protected routes; `/api/v1` alignment; removal of mock and localStorage business operations; missing documented workflows; KPI/demand AI orchestration; deterministic scenario calculations before AI explanation; explicit separation of ISSUE_OUT movement proxies from actual sales; typed/allowlisted AI DTOs and protected service calls; content-based image validation and safe storage; real dashboard analytics; V1–V13 compatibility/data preservation; synchronized docs; and consistent responsive, accessible ERP UI, including RTL wherever Arabic is supported.

**Business-rule constraint:** Follow official requirements under `docs/PROJECT_CONTEXT.md/`, especially `analysis/project-brief-and-prd.md`, `specs/02-module-interface-map.md`, `decision-intelligence/what-if-and-ai.md`, the API catalogue, RBAC matrix, ERD/database notes, testing strategy, and approval register. Do not invent credit, pricing, discount/rounding, accounting, valuation, tax, delivery-capacity, returns, or scenario rules. Exact outstanding decisions are in `DISTRIBUMIND_REQUIRED_DECISIONS.md`. Continue independent work while decisions are pending.

Do not mark a module complete because a table, migration or controller exists. Verify its UI, API, database behavior, required AI, authorization and test/integration evidence.

## 2. Current 22-module matrix

`PARTIAL` means some implementation exists but a workflow or verification is missing. None is complete.

| # | Module | Current implementation | Status and next work |
|---:|---|---|---|
| 1 | Products | List/create/edit/status and unit management; Chrome product edit and unit creation verified | **PARTIAL** — complete role and status edge cases |
| 2 | Categories | List/create/edit/status; Catalog API; V1 | **PARTIAL** — verify hierarchy and status cases in browser |
| 3 | Suppliers | List/create/edit/status; Supplier API; V2 | **PARTIAL** — verify browser actions and supplier code/history requirements |
| 4 | Customers | CRUD/status UI; sales-rep scope; credit exposure API and dialog | **PARTIAL** — verify assignment, credit scopes and credit-limit audit |
| 5 | Warehouses | List/create/edit/status; CRUD/stock API; V5 | **PARTIAL** — verify deactivation and stock view requirements |
| 6 | Purchase Orders | Create/edit/submit/approve/cancel/close UI; receiving states and backfill in V14 | **PARTIAL** — Chrome verified create/edit/submit/approve; cancellation, permissions and remaining procurement requirements need verification |
| 7 | Goods Receipts | Create/view/post UI; accepted-only stock and concurrency checks in PostgreSQL | **PARTIAL** — Chrome verified posting; reversal and broader authorization tests remain |
| 8 | Inventory | Balances, ledger, adjustments, two-stage transfers, reorder/target inputs and low-stock calculation | **PARTIAL** — broader permissions and concurrent warehouse deactivation checks remain |
| 9 | Price Lists | List/detail/edit/tier creation and quotes; V11; price-order and overlap tests | **PARTIAL** — Chrome verified creation and quoting; sales integration and overrides remain |
| 10 | Sales Orders | Priced drafts, fixed discounts, customer scope, confirmation, stock reservation, audited overrides and cancellation | **PARTIAL** — full role matrix, override process beyond the approved direct manager action, and concurrency coverage remain |
| 11 | Fulfilment | Warehouse issue, partial fulfilments, captured cost, history and idempotent retry | **PARTIAL** — complete pick/pack workflow and concurrent fulfilment coverage |
| 12 | Invoices | Fulfilment-based EGP draft/issue/void and prorated totals | **PARTIAL** — expand permission, ageing and calendar-boundary checks |
| 13 | Payments | Manual recording and explicit partial allocations in one transaction | **PARTIAL** — verify multi-invoice concurrency and payment history views |
| 14 | Delivery Plans | Manual stops, active driver/vehicle, load checks, dispatch, outcome/proof and completion verified in Chrome | **PARTIAL** — confirm coordinator/driver record access and broader transition coverage |
| 15 | Vehicles | Live list/create/edit/status; V11; audit events | **PARTIAL** — previous API checks verified; browser actions and assignment remain |
| 16 | Returns | Invoiced-quantity request, inspection, Finance approval and original-price credit, Warehouse receiving | **PARTIAL** — expand mixed dispositions, legacy records and concurrent return testing |
| 17 | Demand Planning | Separate issue-out proxy and actual invoiced units; explanation through typed AI | **PARTIAL** — test additional periods and warehouses against posted activity |
| 18 | Profitability | Issued invoice amounts, captured cost, gross margin and separate delivery costs and return credits | **PARTIAL** — broader reporting filters, unknown costs and allocation rules |
| 19 | What-If Scenarios | Six versioned models, persisted inputs/snapshot/results with optional AI explanation | **PARTIAL** — expand formula and baseline test data, localization and approved unsupported-metric treatment |
| 20 | Users | Live list/create/edit/activate/deactivate; JWT/user API; V10/V13 | **PARTIAL** — service tests exist; latest screen actions need browser/live check |
| 21 | Roles | Fixed role list and assignment support; V10 | **PARTIAL** — custom role/permission CRUD absent/unapproved |
| 22 | Audit Log | Live list/read-only API; V10 | **PARTIAL** — verify all required business actions emit audit events |

Dashboard is outside the 22. It shows operational counts, issued invoice totals and on-time delivery with an optional AI explanation.

The table reflects **22 modules with implemented slices and 0 modules signed off against all requirements**. Sections 3 onward retain historical evidence. Use the current implementation checkpoint and decision register for live resume information.

## 3. Completed changes

### Frontend

- Replaced demo sign-in with Spring login, refresh, logout and `/auth/me`; added protected routes and session-aware shell. API helper normalizes base URL, sends business requests under `/api/v1` and auth requests under `/auth`, retries one protected request after refresh, and handles 204/non-JSON/error responses.
- Removed unused mock business data/store modules and localStorage business operations. `sessionStorage` remains for the active-tab JWT session.
- Connected supported module reads and selected create forms to APIs. Missing workflows render unavailable states instead of fake data.
- Connected operational dashboard counts, KPI explanation, demand plan and demand explanation actions.
- Added vehicle registry list/create/update. User management has list/create/edit/activate/deactivate controls. User form sends role names, matching Spring DTOs (it previously sent role IDs).
- Shared module UI now has dialog semantics, initial focus, Escape close, correct multi-select placeholder behavior, table column scopes, and loading/empty/error feedback. Responsive CSS breakpoints exist.
- No browser, screen-reader, responsive viewport, or RTL verification has been completed.

### Backend, security and database

- JWT refresh tokens now include a random JWT ID to prevent same-second token collisions. Disposable DB auth flow (register, `/auth/me`, refresh, logout, role denial, revoked-token rejection) passed after the fix.
- Current worktree includes customer sales-rep scoping, procurement/inventory changes, public registration/profile changes, fixed role listing, notification list/read APIs, operational dashboard analytics, and vehicle registry API.
- Profile images are decoded as JPEG/PNG, bounded by size/dimensions, stored with UUID names under a normalized uploads path, and not trusted by declared MIME type alone. Old images may remain orphaned; durable storage and retention policy are undecided.
- Audit inserts use explicit JSONB casts instead of binding strings as VARCHAR. Live vehicle create verified audit persistence in the same transaction.
- V1–V13 were reviewed; V13 is in the worktree. Flyway V1–V13 plus Hibernate validation succeeded on disposable PostgreSQL.

### AI

- AI POST payloads use strict feature-specific Pydantic DTOs, reject extra fields, validate bounded/finite values and enforce a 100 KB size cap. A service token is required outside development/test; the browser is not an AI caller.
- Spring KPI and demand orchestration sends backend-calculated values/demand rows. Demand labels ISSUE_OUT as a proxy, not actual sales. AI explains supplied values; it does not invent calculations.
- Fixed Spring request-body serialization/config and FastAPI request-body replay/logging after a live AI call exposed an empty-body/422 issue. KPI/demand mock-mode calls then returned 200; unauthenticated service call returned 401.
- Mock mode remains enabled by default. No paid Anthropic request was made.

## 4. Modified/uncommitted files — preserve all

The worktree was already dirty before this work, so exact attribution for every modification is unavailable. Current `git status --short` includes:

**AI-Service:** modified `.env.example`, `README.md`, `app/config.py`, `app/main.py`, `app/routers/demand.py`, `app/routers/kpi.py`, `app/routers/scenario.py`, `app/schemas/requests.py`, `test_ai_contracts.py`, `test_ai_service.py`, `test_error_handling.py`; new `app/security.py`.

**Backend:** modified `.env.example`, `README.md`, `docker-compose.yml`, `src/main/resources/application.yml`; audit service/repository; auth service, JWT service, user-management service, User model, refresh-token repository, JWT filter, security config, auth controller and DTO; customer service/repository/controller; inventory and stock-transfer controllers; planning/scenario controllers; goods-receipt service; purchase-order repository/controller; goods-receipt controller; supplier and warehouse controllers; AI integration config/client.

**Backend new files:** analytics dashboard service/controller/DTO; fixed role controller; delivery vehicle DTO/controller/repository/service; notifications module; migration `V13__public_registration_profile.sql`; auth/customer/procurement test directories.

**Frontend:** entire `Frontend/` appears untracked. Key source: `src/services/auth.js`, `src/services/api.js`, `src/features/auth/Login.jsx`, `src/app/App.jsx`, `src/app/Shell.jsx`, `src/features/dashboard/Dashboard.jsx`, `src/features/modules/ModulePage.jsx`, `src/styles.css`. `package.json` defines dev/build/preview only; no lint or frontend test script.

**Root/docs/editor:** modified root `README.md` and `docs/PROJECT_CONTEXT.md/api/rest-api-catalogue.md`; new `.vscode/`, `AGENTS.md`, `DISTRIBUMIND_FULL_AUDIT_REPORT.md`, `DISTRIBUMIND_IMPLEMENTATION_PROGRESS.md`, `DISTRIBUMIND_REQUIRED_DECISIONS.md`, and this handover.

Start a new session with `git status --short` and inspect diffs. Do not reset/clean/revert wholesale, overwrite local `.env`, or delete generated/user files. Do not assume every listed file was newly changed by the prior session.

## 5. Verification results and limits

- **AI:** pytest **37 passed**, two upstream deprecation warnings; no paid provider calls. Pytest 8.4.2 is installed in `AI-Service/.venv`.
- **Backend:** Maven BUILD SUCCESS; **20 tests, 0 failures/errors, 11 skipped**. Skips are PostgreSQL Testcontainers tests because the Java Testcontainers client could not use the Docker Desktop endpoint. Build/test used `%TEMP%\distribumind-phase2-maven-verify\pom.xml` and isolated `build` output, preserving `Backend/target`.
- **Existing database:** `distribumind-postgres` was checked read-only; database `distribumind` showed successful Flyway V1–V13. No migration or row change was made against that data-bearing database.
- **Disposable database:** V1–V13 validation/application, Hibernate schema validation, app health, auth, live vehicle operations/audit, and Spring→FastAPI mock KPI/demand were verified. Temporary PostgreSQL container was stopped/removed afterward.
- **Frontend:** Vite production build passed through `dist-phase7` (1,587 modules); latest includes user list/create/edit/status actions and shared accessibility updates. This proves bundling, not screen-level integration.
- **Lint:** `npm run lint` was attempted and failed because no lint script exists; do not report it as a lint pass.
- **Unverified:** real browser interactions, end-to-end role scoping for all modules, screen-reader audit, responsive layout rendering, RTL, actual profile image upload/storage, full workflow tests, Testcontainers suite, and paid-provider mode.

## 6. Environment/configuration snapshot (no secrets)

- Current Docker: `distribumind-postgres` is **Up/healthy**, host `5433` → container `5432`; named persistent volume `distribumind_pgdata`; database `distribumind`. Do not remove the container/volume or reset it.
- Backend is **stopped**. `application.yml` defaults to port 8080 and `localhost:5432/distribumind`; for the currently running local container use `DB_URL=jdbc:postgresql://localhost:5433/distribumind`. Other env keys: `DB_USERNAME`, `DB_PASSWORD`, `SERVER_PORT`, `JWT_SECRET`, `JWT_ACCESS_MINUTES`, `JWT_REFRESH_DAYS`, `CORS_ALLOWED_ORIGINS`, `AI_SERVICE_BASE_URL`, `AI_REQUEST_TIMEOUT_SECONDS`, `AI_SERVICE_TOKEN`.
- Frontend is **stopped**. Vite defaults to 5173. `VITE_API_BASE_URL` example is `http://localhost:8080/api`; helper removes `/api` or `/api/v1` suffix and constructs the business/auth paths. Match it to backend host/port.
- AI service is **stopped**; local port used was 8000. `AI_MOCK_MODE=true` by default; `.env.example` leaves Anthropic credentials/model blank. Outside development/test, configure matching private `AI_SERVICE_TOKEN` in Spring and FastAPI. No secret values are in this document.
- Backend Compose launches PostgreSQL only. Compose port default is 5432 while the current container maps to 5433; inspect local `.env` before starting another stack.
- Temporary verification container (port 55432) and Spring/AI processes are stopped. No local `.env` file contents were read or copied here. Example files contain placeholders/local-development defaults; do not use those as production secrets.

## 7. Blockers and unresolved business decisions

See `DISTRIBUMIND_REQUIRED_DECISIONS.md` for full questions:

1. Credit limit warn/block, override and pending-order inclusion.
2. Weighted-average costing approval and cost source.
3. Currency/EGP, tax, invoice numbering and legal/e-invoice scope.
4. Price-list precedence, overlapping tiers and discount override approval.
5. Sales-order discounts, charges, rounding and authorization.
6. Invoice issue/void; payment allocation, partial/overpayment and unapplied credit behavior.
7. Return window/quantities, approval, inspection, stock and credit note effects.
8. Driver identity and delivery capacity override policy.
9. Deterministic inputs/formulas/baselines for all six What-If scenarios, including demand response, cost allocation, service time, stockout/overdue risk and capacity estimates.
10. Image formats and retention/cleanup (current decode support JPEG/PNG; replaced files can remain).
11. Fixed roles vs custom role/permission administration.
12. Single/multi-company scope, hosting target and need for one complete Compose stack.

Tooling blockers: Java Testcontainers cannot use Docker Desktop endpoint in this environment; no frontend lint/test/browser harness exists. Session token storage is script-readable in `sessionStorage`; evaluate HttpOnly refresh cookies for production. Profile upload storage needs durable deployment configuration/retention. No real Anthropic credentials/provider check.

## 8. Remaining tasks by priority

### P0 — safe resume

1. Read handover, progress, decisions, official PRD/specs and current diffs. Preserve all uncommitted files.
2. Keep the healthy project DB/volume intact. Use a uniquely named disposable PostgreSQL container with a fresh port and no persistent volume for further migration/integration checks.
3. Establish test baseline using commands below. Do not overwrite `Backend/target`.
4. Resolve the supported Docker/Testcontainers Java connection or record a reproducible alternate integration-test setup; do not silently skip these tests.

### P1 — existing APIs and security

5. Exercise JWT refresh/logout/protected routes in actual frontend; decide HttpOnly refresh-cookie migration.
6. Complete DTO-aware edit/status/workflow screens for Products, Categories, Suppliers, Customers, Warehouses, Purchase Orders, Goods Receipts, Inventory/transfers, Vehicles, Users. Verify role restrictions/scope.
7. Add PO create/submit/approve/cancel and receipt create/post; implement movement/adjustment/transfer screens and transaction/concurrency tests.
8. Verify image upload end-to-end; define durable volume and retention before cleanup behavior.
9. Verify audit emission for required actions and add notification business-event fan-out; notification list/read exists only.

### P2 — policy-gated modules

10. After owner decisions, implement pricing, Sales Orders, Fulfilment, Invoices, Payments, Delivery Plans and Returns with explicit DTOs, permissions, transaction/audit tests, and existing-schema compatibility.
11. Implement dynamic role/permission management only if approved.
12. Do not calculate What-If outputs until formulas/assumptions are approved. Persist deterministic calculations/snapshots before sending results for AI explanation.
13. Implement profitability only after costing and sales/finance data decisions are resolved.

### P3 — UI/integration/docs

14. In an approved browser environment, test login, each connected screen, actions/forms, loading/empty/error/success states, keyboard/dialog behavior, charts, logout, desktop/tablet/mobile and accessibility; test Arabic/RTL where supported.
15. Select compatible frontend lint/test tooling and add a real check script; current scripts are only dev/build/preview.
16. Run API/database/AI mock integration tests safely. Do not claim provider-mode verification without configured credentials and approval.
17. Synchronize docs and provide UI/UX report only after screen-level review. Update matrix only with evidence.

## 9. Safe continuation commands

PowerShell commands; run from the indicated directory. Maven uses the isolated temporary POM/output created earlier.

```powershell
# From repository root: backend suite, preserves Backend/target
mvn -o -f "$env:TEMP\distribumind-phase2-maven-verify\pom.xml" test

# From AI-Service:
$env:PYTHONDONTWRITEBYTECODE='1'
$env:DEBUG='false'
$env:ENVIRONMENT='test'
& '.venv/Scripts/python.exe' -m pytest -q -p no:cacheprovider

# From Frontend:
npm run build -- --outDir dist-next
```

When connecting Spring to the existing local container, use host port **5433** in `DB_URL` and set secrets only in local environment. Never use destructive commands such as `docker compose down -v`, volume removal, `git clean`, `git reset`, schema reset, or broad deletion.

## 10. Project notes

- `DISTRIBUMIND_FULL_AUDIT_REPORT.md` is a historical Phase 1 read-only snapshot. Its claims about disconnected frontend, absent AI callers and unverified migrations are superseded by later milestones here and in the implementation progress file.
- `DISTRIBUMIND_IMPLEMENTATION_PROGRESS.md` keeps detailed matrix/history. Its final “Superseding verification update” and “Handover snapshot” are current; older sections are historical.
- `AGENTS.md` asks to preserve functionality, avoid secrets, reuse the design system and verify browser visuals when available.
- Compilation, schema presence and a production bundle do not establish module completion.

## Appendix A. Exact Git worktree inventory at handover

Captured with `git status --short --untracked-files=all` on 2026-12-06. `M` denotes an already tracked file with local changes; `??` denotes an untracked file. The dist directories are generated production bundles from verification phases and are present in the worktree; preserve them unless the owner explicitly asks otherwise. This is a state inventory, not authorship attribution.

```text
 M AI-Service/.env.example
 M AI-Service/README.md
 M AI-Service/app/config.py
 M AI-Service/app/main.py
 M AI-Service/app/routers/demand.py
 M AI-Service/app/routers/kpi.py
 M AI-Service/app/routers/scenario.py
 M AI-Service/app/schemas/requests.py
 M AI-Service/test_ai_contracts.py
 M AI-Service/test_ai_service.py
 M AI-Service/test_error_handling.py
 M Backend/.env.example
 M Backend/README.md
 M Backend/docker-compose.yml
 M Backend/src/main/java/com/distribumind/modules/audit/application/service/AuditService.java
 M Backend/src/main/java/com/distribumind/modules/audit/infrastructure/persistence/repository/AuditEventRepository.java
 M Backend/src/main/java/com/distribumind/modules/auth/application/service/AuthService.java
 M Backend/src/main/java/com/distribumind/modules/auth/application/service/JwtService.java
 M Backend/src/main/java/com/distribumind/modules/auth/application/service/UserManagementService.java
 M Backend/src/main/java/com/distribumind/modules/auth/domain/model/User.java
 M Backend/src/main/java/com/distribumind/modules/auth/infrastructure/persistence/repository/RefreshTokenRepository.java
 M Backend/src/main/java/com/distribumind/modules/auth/infrastructure/security/JwtAuthenticationFilter.java
 M Backend/src/main/java/com/distribumind/modules/auth/infrastructure/security/SecurityConfig.java
 M Backend/src/main/java/com/distribumind/modules/auth/presentation/controller/AuthController.java
 M Backend/src/main/java/com/distribumind/modules/auth/presentation/dto/AuthDtos.java
 M Backend/src/main/java/com/distribumind/modules/customers/application/service/CustomerService.java
 M Backend/src/main/java/com/distribumind/modules/customers/infrastructure/persistence/repository/CustomerRepository.java
 M Backend/src/main/java/com/distribumind/modules/customers/presentation/controller/CustomerController.java
 M Backend/src/main/java/com/distribumind/modules/inventory/presentation/controller/InventoryController.java
 M Backend/src/main/java/com/distribumind/modules/inventory/presentation/controller/transfer/StockTransferController.java
 M Backend/src/main/java/com/distribumind/modules/planning/presentation/controller/PlanningController.java
 M Backend/src/main/java/com/distribumind/modules/planning/presentation/controller/ScenarioController.java
 M Backend/src/main/java/com/distribumind/modules/procurement/application/service/receiving/GoodsReceiptService.java
 M Backend/src/main/java/com/distribumind/modules/procurement/infrastructure/persistence/repository/PurchaseOrderRepository.java
 M Backend/src/main/java/com/distribumind/modules/procurement/presentation/controller/PurchaseOrderController.java
 M Backend/src/main/java/com/distribumind/modules/procurement/presentation/controller/receiving/GoodsReceiptController.java
 M Backend/src/main/java/com/distribumind/modules/suppliers/presentation/controller/SupplierController.java
 M Backend/src/main/java/com/distribumind/modules/warehouses/presentation/controller/WarehouseController.java
 M Backend/src/main/java/com/distribumind/shared/integration/AiIntegrationConfig.java
 M Backend/src/main/java/com/distribumind/shared/integration/AiServiceClient.java
 M Backend/src/main/resources/application.yml
 M README.md
 M docs/PROJECT_CONTEXT.md/api/rest-api-catalogue.md
?? .vscode/settings.json
?? AGENTS.md
?? AI-Service/app/security.py
?? Backend/src/main/java/com/distribumind/modules/analytics/application/service/DashboardService.java
?? Backend/src/main/java/com/distribumind/modules/analytics/presentation/controller/DashboardController.java
?? Backend/src/main/java/com/distribumind/modules/analytics/presentation/dto/DashboardDtos.java
?? Backend/src/main/java/com/distribumind/modules/auth/presentation/controller/RoleController.java
?? Backend/src/main/java/com/distribumind/modules/delivery/application/service/VehicleService.java
?? Backend/src/main/java/com/distribumind/modules/delivery/infrastructure/persistence/VehicleRepository.java
?? Backend/src/main/java/com/distribumind/modules/delivery/presentation/controller/VehicleController.java
?? Backend/src/main/java/com/distribumind/modules/delivery/presentation/dto/VehicleDtos.java
?? Backend/src/main/java/com/distribumind/modules/notifications/api/NotificationFacade.java
?? Backend/src/main/java/com/distribumind/modules/notifications/application/service/NotificationService.java
?? Backend/src/main/java/com/distribumind/modules/notifications/domain/model/Notification.java
?? Backend/src/main/java/com/distribumind/modules/notifications/infrastructure/persistence/repository/NotificationRepository.java
?? Backend/src/main/java/com/distribumind/modules/notifications/presentation/controller/NotificationController.java
?? Backend/src/main/java/com/distribumind/modules/notifications/presentation/dto/NotificationDtos.java
?? Backend/src/main/resources/db/migration/V13__public_registration_profile.sql
?? Backend/src/test/java/com/distribumind/modules/auth/application/service/AuthServiceTest.java
?? Backend/src/test/java/com/distribumind/modules/auth/application/service/UserManagementServiceTest.java
?? Backend/src/test/java/com/distribumind/modules/auth/infrastructure/security/JwtAuthenticationFilterTest.java
?? Backend/src/test/java/com/distribumind/modules/customers/application/service/CustomerServiceTest.java
?? Backend/src/test/java/com/distribumind/modules/procurement/GoodsReceiptConcurrencyIntegrationTest.java
?? DISTRIBUMIND_FULL_AUDIT_REPORT.md
?? DISTRIBUMIND_HANDOVER.md
?? DISTRIBUMIND_IMPLEMENTATION_PROGRESS.md
?? DISTRIBUMIND_REQUIRED_DECISIONS.md
?? Frontend/.env.example
?? Frontend/.gitignore
?? Frontend/README.md
?? Frontend/dist-phase2/assets/index-DRycfsWG.js
?? Frontend/dist-phase2/assets/index-L_UfzL0x.css
?? Frontend/dist-phase2/index.html
?? Frontend/dist-phase3/assets/index-B3RaGF20.js
?? Frontend/dist-phase3/assets/index-C81Xe6y.css
?? Frontend/dist-phase3/index.html
?? Frontend/dist-phase4/assets/index-B3RaGF20.js
?? Frontend/dist-phase4/assets/index-C81Xe6y.css
?? Frontend/dist-phase4/index.html
?? Frontend/dist-phase5/assets/index-C81Xe6y.css
?? Frontend/dist-phase5/assets/index-SDGPdSmq.js
?? Frontend/dist-phase5/index.html
?? Frontend/dist-phase6/assets/index-C81Xe6y.css
?? Frontend/dist-phase6/assets/index-CU7Zl3U-.js
?? Frontend/dist-phase6/index.html
?? Frontend/dist-phase7/assets/index-C81Xe6y.css
?? Frontend/dist-phase7/assets/index-DuGVeL6h.js
?? Frontend/dist-phase7/index.html
?? Frontend/index.html
?? Frontend/package-lock.json
?? Frontend/package.json
?? Frontend/postcss.config.js
?? Frontend/src/app/App.jsx
?? Frontend/src/app/Shell.jsx
?? Frontend/src/features/auth/Login.jsx
?? Frontend/src/features/dashboard/Dashboard.jsx
?? Frontend/src/features/modules/ModulePage.jsx
?? Frontend/src/main.jsx
?? Frontend/src/services/api.js
?? Frontend/src/services/auth.js
?? Frontend/src/styles.css
?? Frontend/tailwind.config.js
?? Frontend/vite.config.js
```
