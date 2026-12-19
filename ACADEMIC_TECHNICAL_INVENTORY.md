# DistribuMind Academic Technical Inventory

Current 19 December 2026 source statistics, accepted decision/forecast scope and final verified presentation configuration are consolidated in the [Academic Evidence Pack](docs/academic-release/ACADEMIC_EVIDENCE_PACK.md) and [Final Academic Release Handover](docs/FINAL_ACADEMIC_RELEASE_HANDOVER.md).

The inventory uses current source files, migration history and verified demo evidence. It does not imply that deferred modules or technologies are implemented.

## Programming languages

| Language | Actual use |
|---|---|
| Java 17 | Spring backend, domain/application/presentation layers |
| JavaScript | React ES modules, frontend utilities and Node tests |
| JSX | React application and reusable workspace components |
| Python 3 | FastAPI AI service and verification/demo scripts |
| SQL | PostgreSQL schema, views, constraints and Flyway migrations |
| CSS | Corporate workspace styling |
| CMD | Windows demo startup and shutdown wrappers |

## Frameworks and libraries

| Layer | Technology |
|---|---|
| Backend | Spring Boot 3.4.2, Spring Web, Spring Security, Spring Data JPA |
| Persistence | PostgreSQL 16.16, Flyway, HikariCP, Hibernate |
| Security | Spring Security, JWT/JJWT 0.12.6, BCrypt |
| Optimization | ojAlgo 55.2.0 |
| API documentation | springdoc OpenAPI 2.8.4 |
| Frontend | React 18.3.1, React Router 6.28.0, Vite 6.4.6 |
| Charts | Recharts 2.15.0 |
| UI assets | Lucide React 0.468.0 |
| Printing | PDFMake 0.2.20 |
| AI service | FastAPI, Pydantic 2.x, Pydantic-Settings, Uvicorn, Anthropic SDK |
| Testing | JUnit 5, Spring Test, Testcontainers, Node test runner, pytest/unittest |

## Architecture

The implementation is a modular monolith:

- React communicates with Spring Boot at `/api/v1`.
- Auth routes remain under `/auth`.
- Spring owns database access and business transactions.
- Feature modules contain controllers, application services, domain models and persistence repositories.
- FastAPI receives only prepared bounded business context from Spring.
- PostgreSQL is the source of operational truth.
- Flyway owns the migration chain.

Primary architecture references:

- [System architecture](docs/PROJECT_CONTEXT.md/architecture/system-architecture.md)
- [Database design](docs/PROJECT_CONTEXT.md/database/database-design-and-erd.md)
- [RBAC matrix](docs/PROJECT_CONTEXT.md/specs/03-rbac-matrix.md)
- [What-If and AI](docs/PROJECT_CONTEXT.md/decision-intelligence/what-if-and-ai.md)

## OOP and SOLID examples

- Encapsulated domain entities:
  - [User.java](Backend/src/main/java/com/distribumind/modules/auth/domain/model/User.java)
  - [Product.java](Backend/src/main/java/com/distribumind/modules/catalog/domain/model/Product.java)
  - [PurchaseOrder.java](Backend/src/main/java/com/distribumind/modules/procurement/domain/model/PurchaseOrder.java)
- Service responsibilities are separated by module:
  - [BillingService.java](Backend/src/main/java/com/distribumind/modules/finance/application/service/BillingService.java)
  - [InventoryPosting.java](Backend/src/main/java/com/distribumind/modules/inventory/application/service/InventoryPosting.java)
  - [AssistantService.java](Backend/src/main/java/com/distribumind/modules/assistant/AssistantService.java)
- Interface/adapter:
  - [InventoryFacade.java](Backend/src/main/java/com/distribumind/modules/inventory/api/InventoryFacade.java)
- Dependency inversion for solvers:
  - [LinearSolver.java](Backend/src/main/java/com/distribumind/modules/optimization/LinearSolver.java)
  - [OjAlgoSolver.java](Backend/src/main/java/com/distribumind/modules/optimization/OjAlgoSolver.java)
- Immutable DTO and result records:
  - [OptimizationModel.java](Backend/src/main/java/com/distribumind/modules/optimization/OptimizationModel.java)
  - [FinancialModels.java](Backend/src/main/java/com/distribumind/modules/finance/application/service/FinancialModels.java)

SOLID is supported by bounded services and interfaces, but the project is not presented as a proof that every module is fully decoupled.

## Implemented design patterns

- Modular monolith
- Repository pattern
- Service and application-layer pattern
- DTO/record projection pattern
- Strategy-like solver interface
- Adapter pattern for the FastAPI AI integration
- Transaction script for controlled posting workflows
- Transactional inventory compensation with retained posting evidence
- Immutable snapshot pattern for printable invoices
- Independent-approval abstraction:
  - [IndependentApproval.java](Backend/src/main/java/com/distribumind/modules/shared/approval/IndependentApproval.java)

No claim is made for unimplemented microservices or autonomous agent patterns.

## Database design

Implemented Flyway migrations run through V46, with V40–V43 reserved and absent:

`1–39,44–46`

Main relationships:

- Supplier 1-to-many purchase orders
- Purchase order 1-to-many purchase order items
- Purchase order 1-to-many goods receipts
- Product and warehouse many-to-many through stock balances
- Stock movements reference inventory operations
- Customer 1-to-many sales orders and invoices
- Sales order 1-to-many fulfilments and invoice allocations
- Payment many-to-many invoice through payment allocations
- Return 1-to-many return items
- Credit notes connect invoices and returns
- Delivery plans 1-to-many stops
- User and role many-to-many through user_roles

## Security

- JWT access tokens and refresh-token sessions
- BCrypt password hashing
- Mock OTP for isolated loopback preview
- Method-level `@PreAuthorize` role checks
- Separate warehouse assignment and record-scope checks
- Independent approvals for protected actions
- Internal bearer token for Spring-to-FastAPI calls
- Bounded, validated AI context and an internal bearer token
- No provider key in frontend or source

## Business algorithms

- Weighted-average inventory valuation:
  [InventoryValuation.java](Backend/src/main/java/com/distribumind/modules/inventory/application/service/InventoryValuation.java)
- PV, FV, NPV, contribution and early-payment calculations:
  [FinancialModels.java](Backend/src/main/java/com/distribumind/modules/finance/application/service/FinancialModels.java)
- Linear, transportation, warehouse, resource and EOQ optimization:
  [OptimizationService.java](Backend/src/main/java/com/distribumind/modules/optimization/OptimizationService.java)
- Independent solver solution verification:
  [SolutionVerifier.java](Backend/src/main/java/com/distribumind/modules/optimization/SolutionVerifier.java)
- Business Intelligence sales, cost, receivable and cash reporting:
  [BusinessIntelligence.java](Backend/src/main/java/com/distribumind/modules/analytics/application/service/BusinessIntelligence.java)

## Source statistics

Run `python -B verification\academic_priority\source_inventory.py` from the root. It enumerates tracked and unignored files and counts UTF-8 physical lines in the listed source directories and project Markdown.

| Area | Files | Lines |
|---|---:|---:|
| Backend Java main | 208 | 18,786 |
| Backend Java tests | 22 | 4,115 |
| Frontend JavaScript | 9 | 875 |
| Frontend JSX | 35 | 5,150 |
| AI Python | 21 | 2,958 |
| Verification Python | 18 | 4,524 |
| Flyway SQL | 42 | 1,612 |
| Frontend CSS | 9 | 487 |
| Project Markdown, excluding dependencies/artifacts | 92 | 10,784 |

Counts are source inventory evidence, not quality or coverage metrics.

## Testing

Existing verification includes:

- JUnit/Spring unit tests
- Testcontainers/Disposable PostgreSQL integration tests
- Warehouse and role-scope tests
- Receipt concurrency tests
- Sales workflow tests
- Assistant PostgreSQL integration tests
- Node test runner
- Python unittest/pytest contract and security tests
- Maven package validation
- Frontend ESLint and Vite production build
- Headless Chrome screenshots and representative browser journeys

## Persistent academic demo verification

The persistent dataset is isolated at `127.0.0.1:55492` in `academic_demo`.

Verified final counts:

- 3 warehouses
- 24 products
- 6 suppliers
- 15 customers
- 30 purchase orders
- 60 sales orders
- 48 invoices
- 48 payments
- 10 posted stock transfers and 153 stock movements
- 36 delivery plans
- 10 returns
- 3 low-stock and 3 out-of-stock balances

Verified December 1–14 counts include 8 purchase orders, 8 receipts, 13 sales orders, 13 invoices, 18 payments and 12 delivered stops.

The known carrying value is EGP 1,841,985.75. Approved credits of EGP 529.00 consist of EGP 366.00 applied and EGP 163.00 available. Recorded payments of EGP 50,921.00 include EGP 30,011.00 allocated and EGP 20,910.00 unapplied. See [final acceptance](FINAL_ACADEMIC_ACCEPTANCE.md) for the history and coverage limitations.

The final live demo does not run the complete suite on every startup.
