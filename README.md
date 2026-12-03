# DistribuMind

**AI-Powered ERP for Small & Medium Wholesale & Distribution Businesses**

This repository contains the project source code and the team's shared documentation. The original consolidated project document is preserved at [`docs/project-documentation.pdf`](docs/project-documentation.pdf). The Markdown files under `docs/` organize its contents by topic for faster team and Claude Code access.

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

- [`docs/analysis/`](docs/analysis/) — overview, discovery, brief, PRD, glossary
- [`docs/architecture/`](docs/architecture/) — system architecture and selected diagrams
- [`docs/backend/`](docs/backend/) — Spring Boot backend structure
- [`docs/frontend/`](docs/frontend/) — React frontend structure
- [`docs/api/`](docs/api/) — REST API catalogue
- [`docs/database/`](docs/database/) — database design and ERD exports
- [`docs/decision-intelligence/`](docs/decision-intelligence/) — What-If and AI design
- [`docs/testing/`](docs/testing/) — testing strategy and demo story
- [`docs/roadmap/`](docs/roadmap/) — development plan
- [`docs/team/`](docs/team/) — team roles and responsibilities
- [`docs/decisions/`](docs/decisions/) — open questions and approval register
- [`docs/prompts/`](docs/prompts/) — ready-to-use prompts for team members

## Team

| Member | Responsibility in the current project plan |
|---|---|
| Rahma Yasser | Frontend |
| Ahmed Mohamed | Backend / Database |
| Juliana Ashraf | Backend / Database |
| Fatma Al-zahraa | Backend / Database |
| Nour Mahmoud | Backend / Database |
| Amr Hatem | AI service |

Detailed proposed module split is in [`docs/team/team-roles-and-responsibilities.md`](docs/team/team-roles-and-responsibilities.md). Confirm ownership with the team before treating the detailed split as final.

## Before implementation

1. Read `CLAUDE.md` and the source PDF.
2. Review [`docs/decisions/open-questions-and-approval.md`](docs/decisions/open-questions-and-approval.md).
3. Confirm TBD decisions with the team/supervisor and record approvals.
4. Agree API contracts and module ownership before parallel implementation.
5. Keep this documentation synchronized with approved changes.

## Status labels

- **Confirmed** — explicitly confirmed in the source document.
- **Proposed** — design recommendation that needs team approval.
- **TBD** — unresolved and requiring a decision.

The consolidated source document is a draft for academic review, not a blanket approval of every design detail.
