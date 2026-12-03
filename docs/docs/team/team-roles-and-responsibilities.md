# Team Roles & Responsibilities

**Source basis:** Section 14 of the project PDF (page 51), plus a proposed practical module split from the team's planning discussion. Confirm the detailed split before treating it as final.

## Current role allocation

| Member | Main role |
|---|---|
| Rahma Yasser | Frontend |
| Ahmed Mohamed | Backend / Database |
| Juliana Ashraf | Backend / Database |
| Fatma Al-zahraa | Backend / Database |
| Nour Mahmoud | Backend / Database |
| Amr Hatem | AI service |

## Proposed backend module split (confirm with team)

- **Ahmed:** backend foundation, project skeleton, Docker setup, database/Flyway setup if approved, authentication/security, audit/notifications, delivery/fleet, returns.
- **Juliana:** catalog, suppliers, procurement, warehouses, inventory, demand planning, analytics queries.
- **Fatma + Nour:** customers, pricing, sales, credit, fulfilment, finance, What-If calculation engine and profitability. Split these into explicit submodules before work starts to avoid overlapping file ownership.
- **Rahma:** React app foundation, shared layout/components, navigation, feature screens and API integration in coordination with backend contracts.
- **Amr:** FastAPI service, Claude API integration, prompts/guardrails, AI endpoints, timeout/fallback behavior and AI evaluation/tests.

## Shared ownership rules

- One named owner per file/module; reviewers can contribute through coordinated PRs.
- Backend publishes/updates API contract before frontend integration.
- Database changes affecting multiple modules must be reviewed by the backend/database owners.
- Cross-module workflows require an integration owner and an agreed end-to-end test.

## Common end-to-end demo flow

Supplier/Product → Purchase Order → Goods Receipt → Inventory → Sales Order → Fulfilment → Invoice/Payment → Delivery → Profitability/What-If → AI explanation.
