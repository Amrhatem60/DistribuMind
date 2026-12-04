# System Architecture

> Architecture context, options, proposed modular monolith, components, data flow, deployment, security, failure handling and ADRs.

**Source:** `project-documentation.pdf`, pages 15–21. This file is an organized extraction, not a replacement for the source PDF.


---

## Source PDF page 15

06 · System Architecture                                                                                                                                     DistribuMind · Project Documentation




 Status: Proposed architecture on the confirmed stack — to be approved after discovery.

 6.1 Context & constraints
 • A university project with a defined feature set and limited implementation time.
 • Core workflows require consistent transactional data across purchasing, inventory, sales, finance and delivery.
 • Decision analysis depends on historical operational data and transparent business formulas.
 • No external integration is mandatory except the Claude API used by the AI service.
 • The system should be understandable to a student development team and straightforward to demonstrate.

 6.2 Quality attributes
  Attribute                           Architectural response
  Maintainability                     Modular monolith with feature-oriented modules and clear layers.
  Data consistency                    PostgreSQL transactions and stock-ledger-based inventory.
  Security                            Spring Security (JWT + RBAC), input validation and audit logging.
  Testability                         Business logic in service/domain layer; repository interfaces isolate persistence.
  Explainability                      Decision engine uses explicit formulas and saved scenario inputs; AI only explains.
  Evolvability                        Adapters isolate optional maps, email, AI and future accounting integrations.


 6.3 Architecture options
  Option                              Advantages                                                   Disadvantages                                                   Decision
  Layered monolith (Spring            Simple deployment; easy transactions; low operational        Requires disciplined module boundaries as code grows.           Recommended
  Boot)                               overhead; suitable for a team project.
  Microservices                       Independent deployment and scaling by service.               Network complexity, distributed transactions, DevOps            Not recommended for MVP
                                                                                                   overhead and harder local demo.
  Serverless                          Managed infrastructure and event-driven scaling.             Vendor coupling and less direct control over long-running       Not needed initially
                                                                                                   transactional workflows.


 6.4 Recommended architecture & rationale
 Use a three-tier web architecture with a modular monolithic Spring Boot backend plus a small stateless AI service. The React frontend communicates with a
 REST API over HTTPS. The backend is divided into presentation/API, application, domain and persistence/infrastructure layers. PostgreSQL stores transactional and
 reporting data. The AI service (FastAPI) is called only by the backend and never touches the database. Optional external services are accessed through adapters, not
 directly from business logic.






---

## Source PDF page 16

06 · System Architecture                                                                                                                              DistribuMind · Project Documentation




 Confirmed technology stack
  Layer                        Selected technology                                                              Purpose
  Frontend                     React.JS; Tailwind CSS; Shadcn/UI; Recharts; Tremor                              Web interface, UI components and dashboards
  Backend                      Java; Spring Boot (Spring Web, Spring Data JPA, Spring Security)                 REST API, persistence and security
  Database                     PostgreSQL                                                                       Relational data and transactions
  AI                           Claude API; Python / FastAPI                                                     AI-powered analysis and service layer
  Supporting (proposed)        Flyway, springdoc-openapi, JUnit 5 + Mockito + Testcontainers, Docker Compose,   Migrations, API docs, testing, repeatable deployment
                               nginx






---

## Source PDF page 17

06 · System Architecture                                                                                                                        DistribuMind · Project Documentation




 6.5 System context & tiers




 • React talks only to the Spring Boot REST API (/api/v1, JSON over HTTPS). Route guards are for usability; permissions are enforced again in the backend.
 • Spring Boot owns all business logic and is the only component that talks to PostgreSQL.
 • AI service is stateless: it receives scenario inputs + computed results, asks Claude for an explanation and returns it. It never decides or writes data (ADR-005).






---

## Source PDF page 18

06 · System Architecture                                                                                                            DistribuMind · Project Documentation




 6.6 Containers / modules
  Module                          Responsibilities                                                      Key data
  Identity & Access               Login, users, roles, permissions.                                     Users, roles, sessions
  Catalog                         Products, categories, units, SKU.                                     Products, categories, units
  Procurement                     Suppliers, purchase orders, receiving.                                Suppliers, POs, receipts
  Inventory                       Warehouses, stock ledger, transfers, reorder alerts.                  Warehouses, balances, movements
  Sales & CRM                     Customers, sales reps, wholesale price lists, orders.                 Customers, price lists, orders
  Finance                         Invoices, payments, credit exposure, cost records.                    Invoices, payments, allocations
  Delivery                        Delivery plans, stops, vehicles, driver assignments.                  Vehicles, plans, stops
  Returns                         Return requests, inspection and disposition.                          Returns, return lines
  Planning & Analytics            Demand summaries, KPIs, profitability, scenarios, AI client.          Metrics, forecasts, scenarios
  Audit & Notifications           Audit events and in-app alerts.                                       Audit events, notifications






---

## Source PDF page 19

06 · System Architecture                                                                                                              DistribuMind · Project Documentation




 6.7 Module map




 6.8 Data flow
 Purchase order → goods receipt → stock movement → warehouse balance → sales order → stock reservation/fulfilment → invoice → payment allocation. Delivery
 planning links fulfilled orders to delivery stops and vehicles. Returns reference the original sale and create a return movement or credit adjustment where approved.
 Analytics reads posted operational records; What-If simulations copy baseline values and apply scenario assumptions without writing operational transactions.

 6.9 Integrations & adapters
 Use an integration-adapter boundary. The MVP can run with only the AI adapter enabled. If enabled later, map routing, email, accounting or payment providers are
 called from backend adapters with timeouts, retries where safe, and stored external reference IDs. Do not store card credentials.






---

## Source PDF page 20

06 · System Architecture                                                                                                                               DistribuMind · Project Documentation




 6.10 Deployment overview




                                                                                            Environments
                                                                                            • Development: React dev server, Spring Boot app, FastAPI (uvicorn) and PostgreSQL started
                                                                                               locally.
                                                                                            • Demo: Docker Compose (nginx, frontend, backend, ai-service, postgres) on one machine or
                                                                                               VPS; HTTPS at the reverse proxy; database not publicly exposed.
                                                                                            • Use environment variables for secrets (DB password, JWT secret, Claude API key); Flyway
                                                                                               runs migrations on backend start; demo data is seeded separately.
                                                                                            • Back up the database before demonstrations and before schema migrations.

 6.11 Security considerations
 • Hash passwords with BCrypt; never store plaintext passwords.
 • Enforce role and resource-ownership checks on the backend (@PreAuthorize + record-scope checks), not only by hiding frontend controls.
 • Validate request payloads (Jakarta Bean Validation) and use JPA/parameterized queries.
 • Use HTTPS in deployed environments; protect tokens and implement expiry/revocation.
 • Log sensitive business actions but avoid logging passwords, tokens or unnecessary personal data.
 • Apply least-privilege database credentials and restrict database network access.
 • Keep the Claude API key only in the AI service environment; send aggregated data only.




---

## Source PDF page 21

06 · System Architecture                                                                                                                                 DistribuMind · Project Documentation




 6.12 Failure modes & recovery
  Failure                                    Handling / recovery
  Database unavailable                       Return controlled service error; do not report transaction success; retry after DB recovery.
  Partial posting failure                    Wrap stock/payment/order posting in a @Transactional service; rollback on failure.
  Duplicate API submission                   Use idempotency keys for critical create/post endpoints where practical.
  External maps/email timeout                Keep core transaction successful; mark integration action pending/failed and retry safely.
  AI service / Claude timeout ★              Return scenario numbers without explanation; mark explanation unavailable; allow retry.
  Invalid stock state                        Reconcile from stock movement ledger; create authorized adjustment with audit reason.
  Bad deployment/migration                   Restore backup or roll forward with tested Flyway migration; document release rollback plan.


 6.13 Trade-offs
 A modular monolith is less independently scalable than microservices, but it reduces deployment and transaction complexity. A relational database is stricter than a
 document store, but fits the connected business entities and integrity rules. Basic manual route planning is less sophisticated than optimization, but it is achievable
 and demonstrable within the project scope. Keeping the AI service separate adds one container but lets the AI work be developed in Python independently of the Java
 backend.

 6.14 Architecture decision records (ADRs)
  ADR               Decision                                                                            Status / rationale
  ADR-001           Use modular monolith (Spring Boot).                                                 Proposed; simplest architecture for a transactional university ERP.
  ADR-002           Use PostgreSQL relational database.                                                 Proposed; supports foreign keys, constraints and ACID transactions.
  ADR-003           Expose REST/JSON API.                                                               Proposed; simple frontend/backend separation and easy testing.
  ADR-004           Use stock movement ledger as inventory source of truth.                             Proposed; preserves traceability and supports audit/reconciliation.
  ADR-005           Keep What-If simulations read-only.                                                 Proposed; prevents analysis from mutating live business data.
  ADR-006 ★         Separate stateless AI service (FastAPI + Claude); Spring Boot is the only caller    Proposed; keeps AI isolated, replaceable and unable to change data.
                    and the only DB owner.
 Architecture approval: Pending. Confirm deployment target, authentication approach (JWT vs session) and whether any integrations are mandatory.



