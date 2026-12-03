# Glossary & Source Note

> Terms, definitions and source/design notes.

**Source:** `project-documentation.pdf`, pages 53–53. This file is an organized extraction, not a replacement for the source PDF.


---

## Source PDF page 53

Appendix A — Glossary · B — Source Note                                                                                                DistribuMind · Project Documentation




 Appendix A — Glossary
  Term                            Meaning
  B2B                             Business-to-business sales from the distributor to shops or companies.
  SKU                             Stock Keeping Unit; unique product identifier.
  PO                              Purchase Order sent to a supplier.
  Goods Receipt                   Record confirming products physically received.
  Stock Ledger                    Chronological record of inventory increases and decreases.
  Fulfilment                      Picking/issuing goods to satisfy a customer order.
  Customer Credit                 Permission to buy now and pay later, subject to a credit limit.
  What-If Simulation              A read-only comparison of baseline metrics and hypothetical inputs.
  RBAC                            Role-Based Access Control.
  MVP                             Minimum Viable Product; smallest release that proves the core workflow.
  ERD                             Entity Relationship Diagram — tables and the relationships between them.
  JWT                             JSON Web Token used for stateless authentication.
  Flyway                          Tool that applies versioned SQL migrations to the database.
  FastAPI                         Python web framework used for the AI service.
  Claude API                      Anthropic’s language-model API used to generate explanations.

 Appendix B — Source and design note
 The business-domain feature baseline is derived from the supplied “ERP Types” PDF, especially the Wholesale & Distribution ERP section on pages 1–2. The additional
 agreed features — Invoicing & Payment Tracking, Stock Alerts & Reorder Levels, Fleet Management, Customer Management and Profit & Cost Analysis — were
 incorporated into the baseline. Architecture, APIs, database entities, priorities and implementation recommendations are proposed analysis for this project and should
 be approved before development.
 Consolidation note: this version replaces the earlier Node.js / TypeScript proposal (sections 6.4, 7, 8 and 17 of the original) with the team’s confirmed stack, adds the
 AI tier, the ERD diagrams, the development plan and the team roles. Items marked ★ are new.

                                                                                      END OF DOCUMENT



