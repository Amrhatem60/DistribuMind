# DistribuMind

## Academic release

This release includes integrated ERP workflows, scoped role authorization, bilingual Arabic/English UX, forecasting, decision intelligence, and advisory optimization. Local development uses the [backend](Backend/README.md), [frontend](Frontend/README.md), and [AI service](AI-Service/README.md) instructions and the corresponding `.env.example` templates. The academic AI runtime uses Mock AI and local Mock OTP.

The persistent demonstration is a separately provisioned, verified synthetic dataset copy. Its database, credentials, build artifacts and media are excluded from Git. To start the approved local demonstration, use the `DistribuMind-Next` checkout with the verified `artifacts/academic-demo` copy and validated PostgreSQL 16 binaries. Copy `stage-env.example.cmd` to a local file outside the repository, adjust its paths, and set `DISTRIBUMIND_STAGE_ENV` to that file. The existing academic machine keeps its default `D:\Dev\DistribuMind-Workspace\stage-env.cmd`. The runtime checks its isolated data directory and dataset markers before starting. `START_DEMO.cmd` opens http://127.0.0.1:15907/login; `STOP_DEMO.cmd` stops only its owned services. On-screen Mock OTP is restricted to the validated local demonstration configuration. A clean clone uses ordinary development startup until an authorized academic copy is provisioned. Commercial deployment and advanced Stage 4 logistics remain deferred.


Phase 2 documentation: [Windows CMD startup and Claude setup](DISTRIBUMIND_AI_INTEGRATION_GUIDE.md), [UI redesign](DISTRIBUMIND_UI_UX_REDESIGN_REPORT.md), [analytics definitions](DISTRIBUMIND_ANALYTICS_METRICS.md) and [test evidence](DISTRIBUMIND_TESTING_REPORT.md).

Phase 2.1: [stabilization handover](DISTRIBUMIND_PHASE2_1_HANDOVER.md), [acceptance test matrix](DISTRIBUMIND_PHASE2_1_TEST_MATRIX.md), and [isolated verification startup](verification/phase21/README.md).

**AI-Powered ERP for Small & Medium Wholesale & Distribution Businesses**

This repository contains the project source code and the team's shared documentation. The original consolidated project document is preserved at [original project PDF](<docs/DistribuMind - Final Project Documentation (2).pdf.pdf>). The Markdown files under `docs/` organize its contents by topic for team reference.

## Technology stack

| Layer | Selected technology |
|---|---|
| Frontend | React.js, Tailwind CSS, Shadcn/UI, Recharts, Tremor |
| Backend | Java, Spring Boot, Spring Web, Spring Data JPA, Spring Security |
| Database | PostgreSQL |
| AI service | Python, FastAPI, Claude API |
| Supporting proposals | Flyway, springdoc-openapi, JUnit 5, Mockito, Testcontainers, Docker Compose, nginx |

Supporting tools are proposals in the source document unless the team explicitly approves them.

## Architecture at a glance

- React communicates only with the Spring Boot REST API (`/api/v1`).
- Spring Boot owns business logic and is the only service that accesses PostgreSQL.
- The AI service is stateless, called by Spring Boot, and does not access the database.
- What-If calculations are deterministic and read-only; AI explains computed results and does not approve decisions or write operational data.
- The recommended backend shape is a modular monolith, not a microservices system. Architecture approval remains pending in the source document.

## Documentation index

- [analysis](docs/PROJECT_CONTEXT.md/analysis/) — overview, discovery, brief, PRD, glossary
- [architecture](docs/PROJECT_CONTEXT.md/architecture/) — system architecture and selected diagrams
- [backend](docs/PROJECT_CONTEXT.md/backend/) — Spring Boot backend structure
- [frontend](docs/PROJECT_CONTEXT.md/frontend/) — React frontend structure
- [api](docs/PROJECT_CONTEXT.md/api/) — REST API catalogue
- [database](docs/PROJECT_CONTEXT.md/database/) — database design and ERD exports
- [decision-intelligence](docs/PROJECT_CONTEXT.md/decision-intelligence/) — What-If and AI design
- [testing](docs/PROJECT_CONTEXT.md/testing/) — testing strategy and demo story
- [roadmap](docs/PROJECT_CONTEXT.md/roadmap/) — development plan
- [team](docs/PROJECT_CONTEXT.md/team/) — team roles and responsibilities
- [decisions](docs/PROJECT_CONTEXT.md/decisions/) — open questions and approval register

## Team

| Member | Responsibility in the current project plan |
|---|---|
| Rahma Yasser | Frontend |
| Ahmed Mohamed | Backend / Database |
| Juliana Ashraf | Backend / Database |
| Fatma Al-zahraa | Backend / Database |
| Nour Mahmoud | Backend / Database |
| Amr Hatem | AI service |

Detailed proposed module split is in [team roles](docs/PROJECT_CONTEXT.md/team/team-roles-and-responsibilities.md). Confirm ownership with the team before treating the detailed split as final.

## Before implementation

1. Read `docs/CLAUDE.md` and the source PDF.
2. Review [approval register](docs/PROJECT_CONTEXT.md/decisions/open-questions-and-approval.md).
3. Confirm TBD decisions with the team/supervisor and record approvals.
4. Agree API contracts and module ownership before parallel implementation.
5. Keep this documentation synchronized with approved changes.

## Status labels

- **Confirmed** — explicitly confirmed in the source document.
- **Proposed** — design recommendation that needs team approval.
- **TBD** — unresolved and requiring a decision.

The consolidated source document is a draft for academic review, not a blanket approval of every design detail.

## Current implementation status

For local startup, follow the [backend](Backend/README.md), [frontend](Frontend/README.md), and [AI service](AI-Service/README.md) instructions. Start PostgreSQL before Spring and point the frontend at the Spring origin. Start the AI service in mock mode to exercise KPI and demand explanations without provider credentials.

This repository contains an in-progress implementation, not a complete ERP. Some frontend modules call Spring APIs; several workflows shown in the original module map still lack backend operations. The root `DISTRIBUMIND_IMPLEMENTATION_PROGRESS.md` tracks module status and evidence, and `DISTRIBUMIND_REQUIRED_DECISIONS.md` records unresolved rules. Database migrations and table existence do not mean their workflows are implemented.
