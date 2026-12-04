# Testing Strategy & Demo Story

> Testing levels, scenarios, sample demo journey and acceptance focus.

**Source:** `project-documentation.pdf`, pages 47–47. This file is an organized extraction, not a replacement for the source PDF.


---

## Source PDF page 47

12 · Testing Strategy & Demo Story                                                                                                        DistribuMind · Project Documentation




 Testing checklist
 • Unit tests (JUnit 5 + Mockito): price selection, credit exposure, stock availability, invoice balance, return quantity and profitability.
 • Integration tests (Spring Boot Test + Testcontainers PostgreSQL): PO receipt posts stock; transfer changes source/destination; fulfilment reduces stock; payment
    allocation reduces invoice balance.
 • Authorization tests: each role can access only permitted endpoints and records.
 • Concurrency tests: two simultaneous fulfilments cannot oversell the same stock.
 • Scenario tests: same baseline snapshot and same inputs produce the same outputs.
 • AI service tests (pytest): prompt building, timeout/fallback behavior, no personal data in payloads (Claude calls mocked).
 • UI tests: form validation, error messages, pagination, filters and status transitions.
 • Recovery tests: database backup restore and safe handling of API/database failure.

 Recommended demo story
   Demo script
   Create a supplier and products → create a purchase order → receive goods into Warehouse A → transfer some stock to Warehouse B → create a B2B customer and price list
   → create and confirm a sales order → fulfil it → issue an invoice → record a partial payment → assign delivery vehicle and complete delivery → open the dashboard → run a
   What-If price or vehicle scenario and show the AI explanation of the difference between baseline and proposed outcome.



