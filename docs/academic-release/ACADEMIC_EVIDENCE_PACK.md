# DistribuMind — Academic Evidence Pack

Scope: source and existing verification evidence available in the priority worktree.
Excluded: operational database, live provider calls, generated dependencies, build outputs and deferred features.

## 1. Technical Inventory

| Area | Technology | Evidence and purpose |
|---|---|---|
| Backend language/runtime | Java 17 | `Backend/pom.xml:18` |
| Backend framework | Spring Boot 3.4.2 | `Backend/pom.xml:7-12` |
| Backend modules | Spring Web, JPA, Security, Validation, Actuator | `Backend/pom.xml:21-70` |
| Persistence | PostgreSQL 16, Flyway | `Backend/pom.xml:72-80` |
| Authentication | JJWT 0.12.6, Spring Security, BCrypt | `Backend/pom.xml:40-58` |
| Optimization | ojAlgo 55.2.0 | `Backend/pom.xml:20-24` |
| API documentation | springdoc 2.8.4 | `Backend/pom.xml:82-86` |
| Frontend | React 18.3.1, React Router 6.28.0 | `Frontend/package.json:1-15` |
| Frontend build | Vite manifest 6.0.5; verified runtime 6.4.6 | `Frontend/package.json:5-10`, existing Vite build output |
| Charts/UI | Recharts 2.15.0, Lucide React 0.468.0 | `Frontend/package.json:12-16` |
| Invoice PDF | PDFMake 0.2.20 | `Frontend/package.json:13` |
| AI service | Python/FastAPI, Pydantic 2.7+, Pydantic-Settings 2.2+, Uvicorn | `AI-Service/requirements.txt:1-5` |
| AI provider | Anthropic SDK 0.40+ | `AI-Service/requirements.txt:5` |
| Testing | JUnit 5/Spring Test, Testcontainers, Node test runner, unittest/pytest | `Backend/pom.xml:88-104`, `Frontend/package.json:5-9`, `AI-Service/test_*.py` |
| Development tools | Maven, npm, VS Code, Chrome DevTools/CDP, Windows CMD | Existing verification scripts and package manifests |

## 2. Source Code Statistics (19 December 2026)

Measured by `python -B verification/academic_priority/source_inventory.py` from tracked and nonignored untracked UTF-8 files in the specified source directories. Counts and physical lines are exact for this worktree snapshot; physical lines include whitespace and comments. Generated dependencies, builds, databases and artifacts are excluded. Earlier declaration/method regex estimates are historical and are not presented as current semantic AST counts.

| Area | Files | Physical lines |
|---|---:|---:|
| Backend production Java | 234 | 22,650 |
| Backend test Java | 30 | 4,688 |
| Frontend JavaScript | 17 | 1,708 |
| Frontend JSX | 45 | 7,239 |
| Frontend CSS | 17 | 1,012 |
| AI Python | 24 | 3,465 |
| Verification Python | 31 | 6,914 |
| Flyway SQL | 42 | 1,612 |

## 3. Object-Oriented Programming

### Encapsulation

- `Product` keeps identity, SKU, category, unit and status as private fields and exposes getters plus `update(...)` and `setStatus(...)`.
- `User` stores credentials and roles privately and exposes controlled setters and role accessors.
- `InventoryValuation.Effect` encapsulates quantity, carrying value, valuation state and unit cost.

Evidence:

- [Product.java](../../Backend/src/main/java/com/distribumind/modules/catalog/domain/model/Product.java:27)
- [User.java](../../Backend/src/main/java/com/distribumind/modules/auth/domain/model/User.java:8)
- [InventoryValuation.java](../../Backend/src/main/java/com/distribumind/modules/inventory/application/service/InventoryValuation.java:15)

### Abstraction

- `LinearSolver` abstracts a solver implementation:

```java
interface LinearSolver {
    Outcome solve(LinearProblem problem);
}
```

- `InventoryFacade`, `CurrentUserFacade`, `DeliveryDrivers`, `ReturnBilling` and `SalesBilling` expose module boundaries.

Evidence:

- [LinearSolver.java](../../Backend/src/main/java/com/distribumind/modules/optimization/LinearSolver.java:8)
- [InventoryFacade.java](../../Backend/src/main/java/com/distribumind/modules/inventory/api/InventoryFacade.java:7)
- [CurrentUserFacade.java](../../Backend/src/main/java/com/distribumind/modules/auth/api/CurrentUserFacade.java:6)

### Inheritance

- `NotFoundException` and `ConflictException` inherit `RuntimeException`.
- `JwtAuthenticationFilter` inherits Spring `OncePerRequestFilter`.
- `SecurityConfig` implements `WebMvcConfigurer`.

Evidence:

- [NotFoundException.java](../../Backend/src/main/java/com/distribumind/shared/exception/NotFoundException.java:2)
- [ConflictException.java](../../Backend/src/main/java/com/distribumind/shared/exception/ConflictException.java:2)
- [JwtAuthenticationFilter.java](../../Backend/src/main/java/com/distribumind/modules/auth/infrastructure/security/JwtAuthenticationFilter.java:19)
- [SecurityConfig.java](../../Backend/src/main/java/com/distribumind/modules/auth/infrastructure/security/SecurityConfig.java:29)

### Polymorphism

- `OjAlgoSolver implements LinearSolver` provides the concrete solve behavior.
- `BillingService implements ReturnBilling`, `InventoryService implements InventoryFacade`, and `NotificationService implements NotificationFacade`.
- Java interface dispatch and Spring dependency injection allow implementations to replace infrastructure without changing callers.

Evidence:

- [OjAlgoSolver.java](../../Backend/src/main/java/com/distribumind/modules/optimization/OjAlgoSolver.java:13)
- [BillingService.java](../../Backend/src/main/java/com/distribumind/modules/finance/application/service/BillingService.java:32)
- [InventoryService.java](../../Backend/src/main/java/com/distribumind/modules/inventory/application/service/InventoryService.java:427)

## 4. SOLID Principles

| Principle | Evidence | Strength |
|---|---|---|
| SRP | `InventoryValuation` owns valuation rules; `FinancialModels` owns financial calculations; `AccountAuthority` owns privileged-account checks; `AssistantService` owns conversations and bounded context. | Strong |
| OCP | `LinearSolver` permits a different solver implementation; scenario calculation dispatches types through separate switch branches and model classes. | Strong at solver boundary; partial at scenario switch expansion |
| LSP | `OjAlgoSolver` substitutes for `LinearSolver`, including the `Outcome` contract. | Partial: no formal alternate implementation/substitution suite proves all edge cases |
| ISP | Focused interfaces include `InventoryFacade`, `CurrentUserFacade`, `DeliveryDrivers`, `SalesBilling`, `ReturnBilling` and `LinearSolver`. | Strong where interfaces are module-specific |
| DIP | `OptimizationService` depends on `LinearSolver`; Spring injects `OjAlgoSolver` construction. Spring services also depend on repository and facade abstractions. | Strong |

Examples of non-evidence:

- Large services such as `AssistantService` and `FulfilmentService` have several responsibilities and should not be presented as perfect SRP implementations.
- Record declarations do not prove SOLID compliance by themselves.

## 5. Design Patterns

- **Layered modular monolith:** controllers → application services → domain/entities → repositories/SQL.
- **Repository pattern:** Spring JPA repositories and custom JDBC repositories.
- **MVC/API controller pattern:** REST controllers, DTO records and services.
- **Strategy:** `LinearSolver` plus `OjAlgoSolver`.
- **Adapter:** `AiServiceClient` adapts Spring to FastAPI/HTTP.
- **Facade:** `InventoryFacade`, `CurrentUserFacade`, `DeliveryDrivers`, `ReturnBilling` and `SalesBilling`.
- **DTO/Value Object:** Java records in `OptimizationModel`, `FinancialModels`, billing, transfer and sales DTO packages.
- **State machine-like status control:** purchase, transfer, shipment, invoice and delivery status transitions.
- **Transaction/idempotency/retry:** `@Transactional`, `@RetryInventoryTransaction`, idempotency UUID keys and replay checks.
- **Snapshot pattern:** printable invoice and scenario snapshot data.
- **Saga-like compensation:** inventory operation/compensation records and immutable journal evidence.
- **Dependency injection:** Spring constructor injection throughout services/controllers.

## 6. System Architecture

React sends authenticated REST/JSON calls to Spring. Spring owns PostgreSQL and all business transactions. PostgreSQL, JPA entities and Flyway migrations preserve ERP state. FastAPI receives only authorized bounded metrics from Spring and returns explanations; it has no direct database access. The optimization layer uses ojAlgo inside Spring for deterministic solver operations. The AI, database and frontend are separate runtime components.

```mermaid
flowchart LR
    U[Employee / Manager / Finance / Warehouse] --> F[React 18 + Vite]
    F -->|HTTP/JSON REST (local demo)| S[Spring Boot Modular Monolith]
    S -->|JPA/JDBC| P[(PostgreSQL 16)]
    S -->|Flyway startup| P
    S -->|Authorized aggregate facts| A[FastAPI AI Service]
    A -->|Mock or Anthropic provider| AI[Claude API or deterministic mock]
    S --> O[ojAlgo optimization engine]
    S --> BI[BI, Finance, Profitability, Reports]
    S --> ERP[Catalog / Procurement / Inventory / Sales / Delivery / Returns]
```

## 7. Software Requirements

Functional requirements evidenced:

- Authenticate users and support Mock OTP, refresh/logout and account activation.
- Restrict actions by fixed roles, warehouse assignment and record ownership.
- Preserve independent approval and deny self-approval.
- Maintain product, supplier, customer, warehouse and price-list masters.
- Create, submit and approve purchase orders.
- Receive goods, update inventory and record stock movements.
- Reserve stock, confirm sales, pick/pack, fulfil and deliver.
- Issue invoices, record payments and allocate settlements.
- Create, inspect and credit eligible returns.
- Produce stock health, procurement, delivery, receivables and profitability reports.
- Calculate TVM, early payment, What-If and optimization scenarios.
- Persist assistant conversations and return authorized calculated metrics.

Non-functional requirements evidenced:

- Loopback isolation for academic verification.
- PostgreSQL referential integrity, transactions and Flyway migrations.
- JWT expiry/revocation and role/warehouse scope checks.
- Audit and immutable posted-record protections.
- Input limits, response limits and payload allowlists.
- AI timeout and provider-failure handling.
- 40-digit financial working precision and documented rounding.
- No fabricated values for missing COGS or unsupported forecasts.
- Responsive Corporate Premium React interface.
- Deterministic solver verification and solver limits.

## 8. UML

### High-level Use Case Diagram

```mermaid
flowchart LR
  Purchasing[Purchasing]
  Manager[Manager]
  Warehouse[Warehouse]
  Sales[Sales Representative]
  Delivery[Delivery Coordinator / Driver]
  Finance[Finance]
  Admin[Administrator]

  Purchasing --> UC1([Create and submit purchase order])
  Manager --> UC2([Approve purchase order])
  Warehouse --> UC3([Receive and post goods])
  Sales --> UC4([Create and confirm sales order])
  Warehouse --> UC5([Pick and pack shipment])
  Delivery --> UC6([Dispatch and deliver shipment])
  Warehouse --> UC7([Post fulfilment])
  Finance --> UC8([Issue invoice])
  Finance --> UC9([Record and allocate payment])
  Manager --> UC10([View BI and run analysis])
  Manager --> UC11([Ask AI Assistant])
  Admin --> UC12([Manage users and roles])
```

### Focused Class Diagram

```mermaid
classDiagram
  class SalesOrderService {
    +saveDraft(...)
    +confirm(...)
    +cancel(...)
  }
  class ShipmentService {
    +pick(...)
    +pack(...)
    +dispatch(...)
  }
  class FulfilmentService {
    +post(...)
  }
  class BillingService {
    +createInvoice(...)
    +issue(...)
    +recordPayment(...)
  }
  class InventoryService {
    +issueForFulfilment(...)
  }
  class OptimizationService {
    +solve(Scenario)
  }
  class LinearSolver {
    <<interface>>
    +solve(LinearProblem)
  }
  class OjAlgoSolver {
    +solve(LinearProblem)
  }
  class AssistantService {
    +send(...)
    +retry(...)
  }

  SalesOrderService --> ShipmentService
  ShipmentService --> FulfilmentService
  FulfilmentService --> InventoryService
  FulfilmentService --> BillingService
  OptimizationService --> LinearSolver
  OjAlgoSolver ..|> LinearSolver
```

### Sales-to-Payment Sequence Diagram

```mermaid
sequenceDiagram
  actor Sales as Sales Rep
  participant SO as SalesOrderService
  participant SH as ShipmentService
  participant WH as Warehouse
  participant FL as FulfilmentService
  participant DL as Delivery Plan
  participant BI as BillingService
  participant FI as Finance

  Sales->>SO: saveDraft / confirm
  SO-->>Sales: CONFIRMED and reserved stock
  WH->>SH: pick and pack
  WH->>DL: dispatch packed shipment
  DL-->>WH: verified dispatch and proof
  WH->>FL: post fulfilment
  FL->>FL: issue stock and capture cost
  FI->>BI: create and issue invoice
  FI->>BI: record and allocate payment
  BI-->>FI: invoice settlement
```

Note: the current `FulfilmentService.post()` implementation returns an HTTP 409 for a new issue and only has a completed idempotent replay path in the source trace. This sequence describes the designed dispatch-to-post workflow, not an uninterrupted final acceptance result.

### AI Assistant Sequence Diagram

```mermaid
sequenceDiagram
  actor User
  participant UI as AssistantPage
  participant AC as AssistantController
  participant AS as AssistantService
  participant ERP as ERP/BI/OR/What-If Services
  participant AI as AiServiceClient
  participant PY as FastAPI AI Service

  User->>UI: Enter supported English question
  UI->>AC: POST /conversations/{id}/messages
  AC->>AS: send(id, requestId, text)
  AS->>AS: Validate owner, scope and request replay
  AS->>ERP: Read authorized calculated facts
  ERP-->>AS: Metrics, period and limitations
  AS->>AI: Send minimized canonical business context
  AI->>PY: POST /ai/assistant with Bearer token
  PY-->>AI: Mock/Claude/local response
  AI-->>AS: Explanation and provenance
  AS-->>AC: Persisted reply and metrics
  AC-->>UI: History with exact figures and source
```

## 9. Mathematical Models

### Linear Programming

The general model is implemented as:

\[
\min/\max Z=\sum_j c_jx_j
\]

subject to lower/upper bounds and constraints:

\[
l_i \le \sum_j a_{ij}x_j \le u_i
\]

Evidence: `OptimizationModel`, `ProblemValidation`, `OjAlgoSolver`, `SolutionVerifier`.

Verified example: linear programming objective EGP 420.

### Transportation

\[
\min Z=\sum_{r} c_rx_r
\]

subject to:

\[
\sum_{d}x_{s,d}\le C_s
\]

and

\[
\sum_sx_{s,d}=D_d
\]

Verified example:

\[
Z=5(200)+7(300)+12(0)=3100
\]

against a baseline EGP 6,000 and savings EGP 2,900.

Evidence: `AllocationFormulation.java`, `or-formulation` checkpoint.

### Warehouse Allocation

The formulation uses warehouse supply ceilings and exact destination demand:

\[
\min Z=\sum_{w,d}c_{w,d}x_{w,d}
\]

subject to warehouse available-stock ceilings and exact demand equations.
Verified objective: EGP 320.

### Resource Allocation

The formulation uses provider capacity limits and exact requirement equations:

\[
\sum_p x_{p,r}\le C_p,\qquad \sum_p x_{p,r}=R_r
\]

Verified objective: EGP 2,960.

### Economic Order Quantity

Analytical EOQ:

\[
q^*=\sqrt{\frac{2DS}{H}}
\]

where \(D\) is annual demand, \(S\) is ordering cost and \(H\) is annual holding cost.

Verified demo:

\[
D=10{,}000,\ S=100,\ H=2
\]

\[
q^*=1000,\quad C(q)=2{,}000
\]

Evidence: `EoqModel.java:13-47`.

### Weighted Average Cost

For positive incoming stock:

\[
\text{newKnownValue}=\text{oldKnownValue}+\text{incomingValue}
\]

For issue:

\[
\text{issuedCost}
=\frac{\text{knownValue}\times |\Delta q|}{\text{oldQuantity}}
\]

The implementation holds known value, unknown value and pending-opening states explicitly.

Evidence: [InventoryValuation.java](../../Backend/src/main/java/com/distribumind/modules/inventory/application/service/InventoryValuation.java:20)

### Financial Intelligence

- Gross contribution: net sales minus recorded COGS.
- Margin: gross profit divided by net sales.
- Receivables: invoice total minus payment allocations minus approved credits.
- Aging uses due-date buckets.
- Cash allocation percentage: allocated cash divided by received cash.

Evidence: `SalesIntelligence.java`, `ReceivablesRepository.java`, `ProfitabilityService.java`.

### Time Value of Money

Present value:

\[
PV=\frac{FV}{(1+r)^t}
\]

Future/required collection:

\[
FV=PV(1+r)^t
\]

Discounted contribution and NPV sum signed discounted cash flows.
Verified half-year example: EGP 89,442.72 from EGP 100,000 at 25% for 0.5 years.

Early payment break-even:

\[
d^*=1-(1+r)^{-\Delta t}
\]

Evidence: [FinancialModels.java](../../Backend/src/main/java/com/distribumind/modules/finance/application/service/FinancialModels.java:37)

### What-If Analysis

The model stores a baseline snapshot and compares entered assumptions to deterministic results.
Examples include price change, new warehouse, larger purchase, additional vehicles, credit change and supplier change.

Verified fixture:

- EGP 100 baseline contribution
- EGP 150 proposed contribution

Evidence: `ScenarioCalculator.java`, `docs/PROJECT_CONTEXT.md/decision-intelligence/what-if-and-ai.md`.

## 10. Software Testing

Existing verified evidence:

- Phase 3.0-A: 37/37 reproduced backend tests in the final remediation run; 0 failures/errors/skips.
- Phase 3.0-B4: full backend 61 tests with 0 skips/failures/errors.
- Phase 3.0-C: 68 passing backend tests and two targeted checks retained.
- Phase 3.0-E: 55 ERP PostgreSQL tests, 21 backend unit tests and 9 frontend tests reported.
- BI/AI checkpoint: 35 backend unit tests, 12 frontend tests, 55 ERP regression tests and 33 selected Python tests reported.
- OR formulation: 21 frontend tests, including nine formulation tests; Chrome verified all five models.
- Assistant native PostgreSQL suite: 8 tests reported passed.
- Printable invoice: 21 backend unit tests and 55 ERP PostgreSQL tests reported.

Current priority release PASS, 19 December 2026: 35/35 frontend tests, 26/26 targeted Java tests, lint and production build, 45 authenticated route checks across nine roles, financial reconciliation, English/Arabic PDF, grounded Egyptian Arabic stock intent, forecasting and risk references, unchanged disposable ERP and invoice snapshot fingerprints. The 26 Python tests from the accepted Phase 3 checkpoint remain valid for unchanged Python source. Current local AI/forecast service was exercised. Historical suite counts overlap and must be cited separately. Final presentation Mock OTP runtime on 15889 passed English Manager and Arabic Purchasing sign-in, Arabic-Indic digits, logout, role denial, registration entry, and forwarded-request rejection. The ordinary password preview reports Mock OTP disabled. See [Priority release checkpoint](../PRIORITY_RELEASE_COMPLETION_CHECKPOINT.md) and [Final handover](../FINAL_ACADEMIC_RELEASE_HANDOVER.md).

## 11. Presentation Evidence

Strong existing genuine screenshots:

- [artifacts/academic-demo/screenshots/02-dashboard.png](../../artifacts/academic-demo/screenshots/02-dashboard.png)
- [artifacts/academic-demo/screenshots/03-business-intelligence.png](../../artifacts/academic-demo/screenshots/03-business-intelligence.png)
- [artifacts/academic-demo/screenshots/04-operations-research.png](../../artifacts/academic-demo/screenshots/04-operations-research.png)
- [artifacts/academic-demo/screenshots/05-assistant.png](../../artifacts/academic-demo/screenshots/05-assistant.png)
- [artifacts/academic-demo/screenshots/08-dashboard-december.png](../../artifacts/academic-demo/screenshots/08-dashboard-december.png)
- [artifacts/academic-demo/screenshots/09-business-intelligence-december.png](../../artifacts/academic-demo/screenshots/09-business-intelligence-december.png)
- [artifacts/academic-demo/screenshots/10-profitability-december.png](../../artifacts/academic-demo/screenshots/10-profitability-december.png)
- [artifacts/academic-demo/screenshots/11-stock-health.png](../../artifacts/academic-demo/screenshots/11-stock-health.png)
- [artifacts/academic-demo/screenshots/12-stock-transfers.png](../../artifacts/academic-demo/screenshots/12-stock-transfers.png)
- [artifacts/academic-demo/screenshots/13-sales-order-states.png](../../artifacts/academic-demo/screenshots/13-sales-order-states.png)
- [artifacts/academic-demo/screenshots/14-assistant-enriched.png](../../artifacts/academic-demo/screenshots/14-assistant-enriched.png)

Strong technical evidence for slides:

- Weighted-average inventory posting and immutable stock movements.
- Independent warehouse approval and live assignment scope.
- Financial PV/NPV/early-payment calculations.
- Five verified OR models and reference outputs.
- Bi-directional Spring/FastAPI integration with mock/real provider separation.
- Mermaid and UML diagrams derived from actual source.
- Browser/API/PostgreSQL verification evidence.
- Printable invoice snapshot immutability.

## 12. Implementation Status and Recent Decision Intelligence

| Area | Current accepted academic scope |
|---|---|
| ERP | Products, units, categories, suppliers, customers, warehouses, purchase orders, goods receipts, inventory and transfers, pricing, sales, fulfilment, invoices, payments, returns, delivery, vehicles, notifications, users, roles and audit. Existing authorization and approved transaction controls retained. |
| Sales/finance | Dispatch stock issue and delivery-gated billing preserved; effective invoice collection classification uses authoritative balance and Cairo date. DM-INV-0013: 642 - 321 - 43 = 278 EGP. Historical header/line residual 3,782 EGP remains documented. |
| BI/What-If | Dashboard, BI, profitability, receivables, cash, PV/NPV/early-payment calculations, scenario comparison and sensitivity; recorded line contribution is distinct from net profit. |
| Original OR | LP, transportation, warehouse allocation, resource allocation and analytical EOQ. Existing reference: transportation optimum EGP 3,100 with EGP 2,900 baseline savings. Mathematical formulations remain technical evidence; ordinary users use business recommendations. |
| Advanced procurement/inventory | Constrained EOQ/discount rules, supplier and multi-product lot allocation, period inventory planning and stock redistribution. [Phase 1](../ADVANCED_PROCUREMENT_INVENTORY_OPTIMIZATION_CHECKPOINT.md). |
| Mathematical/resource optimization | Capacity and product mix LP/MILP, multidimensional load advice, assignment, multi-product distribution, epsilon-constraint/scenario comparison; independently verified solver results. [Phase 2](../ADVANCED_MATHEMATICAL_RESOURCE_OPTIMIZATION_CHECKPOINT.md). |
| Risk/uncertainty | Fixed-plan stress, seeded Monte Carlo, robust minimax procurement and two-stage stochastic expected-cost planning. Reference expected demand 108, shortage probability 30%, unmet 12, robust order/cost 140, stochastic common order 100 and expected cost 136. User-provided scenario probabilities are conditional assumptions. [Phase 3](../RISK_UNCERTAINTY_OPTIMIZATION_CHECKPOINT.md). |
| Forecasting | Naive, moving average, exponential smoothing, ridge trend, seasonal naive and Croston SBA with eligibility checks, rolling evaluation and chronological holdout where history permits. Forecast targets recorded issues; stock, shortage, remaining and replenishment review use existing authorized inventory. [V2](../DEMAND_FORECASTING_V2_CHECKPOINT.md). |
| Assistant | Java deterministic authorized queries and solver/forecast contracts, FastAPI bounded anonymous facts and optional mock/provider narrative; local Egyptian Arabic stock intent with four out-of-stock and three low-stock balances in the verified fixture. No live paid Anthropic evidence. |
| Bilingual | `LocaleProvider`, `locale.js`, `messages.js`, `operations.js`, local Inter/Cairo fonts, RTL/LTR shell, locale formatting and operational localization. PDFMake A4 LTR/RTL; immutable snapshot with separately dated current settlement, Amiri/browser-shaped high-resolution Arabic runs. |
| Security | Spring Security, JWT access/refresh, BCrypt, RBAC, warehouse assignment scope, independent approvals, guarded Mock OTP local academic profile. Existing production default false and forwarded request rejection verified. |
| Release | Compact priority academic acceptance PASS/GO. Full commercial readiness, statutory certification, exhaustive localization/accessibility, advanced routing, Phase D and autonomous agents remain deferred. Persistent demo points to an older accepted artifact and was preserved; final presentation uses the verified disposable OTP runtime. |

Actual code references for new capabilities: `Backend/src/main/java/com/distribumind/modules/optimization/{LinearSolver,OjAlgoSolver,AdvancedProcurementService,ResourcePlanningService,RiskPlanningService}.java`, `Backend/src/main/java/com/distribumind/modules/planning/application/service/ForecastService.java`, `AI-Service/app/services/forecasting.py`, `Backend/src/main/java/com/distribumind/modules/assistant/{AssistantQuestion,AssistantQueries,AssistantService}.java`, `Backend/src/main/java/com/distribumind/modules/auth/application/service/MockOtpMode.java`, `Frontend/src/i18n/LocaleProvider.jsx`, `Frontend/src/features/modules/invoice/invoiceDefinition.js`. Earlier OOP/SOLID/design-pattern descriptions apply to the modular monolith and its explicit interface boundaries. Local academic HTTP loopback is the tested deployment; production HTTPS and security certification are outside this gate.
