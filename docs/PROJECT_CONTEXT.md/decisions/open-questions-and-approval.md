# Open Questions & Approval Register

> All TBD/proposed decisions, approvals and sign-off items. Do not treat unresolved items as confirmed.

**Source:** `project-documentation.pdf`, pages 52–52. This file is an organized extraction, not a replacement for the source PDF.


---

## Source PDF page 52

15 · Open Questions & Approval                                                                                                                       DistribuMind · Project Documentation




 Decisions
  Decision                        Selected / suggested value                                                                                           Owner / status
  Technology stack                React.JS; Tailwind CSS; Shadcn/UI; Recharts; Tremor; Java + Spring Boot; PostgreSQL; Claude API; Python / FastAPI.   Selected by team
  Backend framework               Spring Boot: Spring Web, Spring Data JPA, Spring Security.                                                           Selected by team
  ORM                             Spring Data JPA / Hibernate (+ Flyway for migrations).                                                               Selected with backend stack
  Authentication                  Short-lived JWT + refresh token (Spring Security) or secure session.                                                 TBD
  Costing method                  Weighted average cost per product/warehouse is implemented for goods receipts (D2/V12).                              Supervisor confirmation remains required before release
  Credit policy                   Warn at limit; manager override with audit; optionally hard-block above limit.                                       Business rule confirmation
  Route planning                  Manual stop sequence with vehicle capacity checks.                                                                   MVP default
  Demand planning                 Historical average over selected period with transparent method label.                                               MVP default
  Currency and locale             EGP; English-first; timezone configured for Egypt.                                                                   Confirm
  Hosting                         Local Docker Compose for demo; cloud deployment only if required.                                                    TBD
  AI usage                        Explanations only (scenarios, KPIs, demand); no automatic decisions; no personal data sent.                          Proposed
  Regulatory scope                No compliance claim; validate any tax/e-invoice requirement separately.                                              Supervisor / domain review


 Other open questions
 • Confirm project deadline, supervisor rubric and expected demonstration duration.
 • Confirm whether the application is single-company only or must support multiple legal entities.
 • Confirm credit policy: warning vs hard block, and how pending orders count toward exposure.
 • Confirm whether route planning is manual sequencing or map-assisted.
 • Confirm whether EGP and Egypt-specific tax/e-invoice requirements are needed for the demo.

 Approval checklist
 • Discovery answers and assumptions reviewed by the team.
 • MVP scope and exclusions accepted.
 • Functional requirements and priorities accepted.
 • Architecture, stack and deployment approach accepted.
 • API catalogue and relational model (ERD) reviewed.
 • Decision Intelligence scenario formulas, AI guardrails and limitations accepted.
 • Development plan and team roles accepted.

  Approval role                                     Name                                                 Signature / decision                           Date

  Product Owner / Team Lead                         TBD                                                  Pending                                        TBD

  Technical Lead                                    TBD                                                  Pending                                        TBD

  Project Supervisor                                TBD                                                  Pending                                        TBD

