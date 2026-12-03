# CLAUDE.md — DistribuMind Project Instructions

## 1. Source of truth

- The original project specification is `docs/project-documentation.pdf`.
- Topic-organized Markdown extracts are under `docs/`; they are navigation aids and must remain consistent with the PDF.
- Preserve the source status labels: **Confirmed**, **Proposed**, and **TBD**. Never silently turn a proposal or TBD into a confirmed requirement.
- If sources conflict or a requirement is unclear, stop and report the conflict. Do not invent business rules.

## 2. Project identity and stack

DistribuMind is a web ERP for wholesale and distribution businesses.
- Frontend: React.js, Tailwind CSS, Shadcn/UI, Recharts, Tremor.
- Backend: Java + Spring Boot (Spring Web, Spring Data JPA, Spring Security).
- Database: PostgreSQL.
- AI: Python + FastAPI + Claude API.
- Proposed supporting tools include Flyway, springdoc-openapi, JUnit 5, Mockito, Testcontainers, Docker Compose and nginx; confirm adoption with the team.

## 3. Architecture boundaries

- Recommended architecture is a modular monolith in Spring Boot plus a separate stateless AI service. Architecture approval is marked pending in the source.
- React calls Spring Boot REST API only. Never call Claude or the AI service directly from the browser.
- Spring Boot owns business logic and is the only component that accesses PostgreSQL.
- AI service receives scenario inputs and already-computed results, returns an explanation, and must not access the database, mutate operational data, or approve decisions.
- What-If calculations must be deterministic, transparent, and read-only. AI explains results; it does not calculate authoritative business values.

## 4. Domain integrity rules

- Follow the source document's stock movement ledger approach: `stock_movements` is the inventory source of truth; `stock_balances` is a transactionally maintained projection.
- Do not edit posted stock movements in place. Corrections must follow an authorized, auditable adjustment flow consistent with approved business rules.
- Keep critical multi-record operations transactional (e.g. receiving, fulfilment, payment allocation).
- Preserve audit history for important actions.
- Do not invent credit policy, costing method, tax behavior, route optimization, or authentication decisions while they remain TBD.

## 5. API and database discipline

- API base path in the catalogue is `/api/v1`; JSON payloads. Treat the catalogue as a proposed contract until backend/frontend agree and publish the final OpenAPI schema.
- Validate role permissions and record scope on the backend; frontend route guards are usability only.
- Critical action endpoints must safely reject or handle duplicate submissions.
- Use migrations for schema changes if Flyway is approved. Never make undocumented schema changes.
- Use precise decimal types for money/quantities as described in the database design; avoid floating-point money calculations.

## 6. Team collaboration

- Respect module ownership recorded in `docs/team/`. Detailed ownership is a working proposal until confirmed by the team.
- Before implementing a feature, inspect its requirements, dependencies, related tables, API contract, authorization rules, edge cases and tests.
- Do not modify another member's owned module or shared contracts without coordination.
- Prefer small, reviewable branches/PRs and communicate shared-file changes. The exact Git workflow is a team convention to agree, not a business requirement.

## 7. Required workflow before coding

1. Read this file and relevant `docs/` pages.
2. Identify confirmed requirements, proposed design, and unresolved questions.
3. List files/modules to be changed and dependencies.
4. Define request/response contracts and data changes before implementation.
5. Implement only the approved scope.
6. Add/update tests and documentation.
7. Report changed files, tests run, known limitations, and any decisions needed.

## 8. Definition of done

A feature is not complete merely because it compiles. Verify applicable acceptance criteria, validation, authorization, error handling, transactional behavior, tests, API documentation, and integration with dependent modules. Do not claim tests passed unless they were actually run.

## 9. Missing information

When a task depends on a TBD decision, do not guess. Explain the blocker, offer a clearly labeled temporary implementation only if it can be safely isolated/configured, and request the required team decision.
