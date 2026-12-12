# Phase 3.0-C implementation

Active scope follows [Academic Release V1.0](DISTRIBUMIND_ACADEMIC_RELEASE_ROADMAP.md). Detailed source analysis and planned cases are retained locally under `artifacts/phase30c-preimplementation/`.

| Step | Scope | Status |
|---|---|---|
| C1 | Durable reservation, customer-serialized exposure, prepaid commitment, bounded independent exceptions and cancellation | VERIFIED in focused PostgreSQL tests |
| C2 | Pick, pack, shipment dispatch through V33 safety and V36 inventory posting, shipment-specific delivery proof and remainder closure | VERIFIED in focused PostgreSQL tests |
| C3 | Eligible invoice, payment allocation and credit balance, compensating corrections, safe returns and cost provenance | VERIFIED in focused PostgreSQL tests |
| C4 | Isolated regression, migrations, transaction and authorization checks, one browser walkthrough | VERIFIED |

Use additive migrations and preserve V1–V36. Preserve the existing warehouse and identity grants, B0-E01–E03 holds, historical custody and AI disabled. Phase 3.0-D owns failed-delivery recovery, partial delivery inside a shipment and scheduling.

## Implemented boundaries and migrations

| Migration | Policy and data model |
|---|---|
| V37 | C-D2. Adds the commercial commitment, approved terms snapshot, prepaid reservation and credit exception proposal linked to independent review. Reservation is required for new confirmation. Credit approval is bound to the customer, revision, projected exposure, amount and expiry. |
| V38 | C-D1. Adds shipment and picked quantities, links stops to explicit shipments and records short closures. Dispatch validates current permissions and measured capacity, consumes the reservation and captures the inventory issue in one transaction. Billing requires matching delivery proof. Historical shipments without proof remain held. |
| V39 | C-D3 and C-D4. Adds signed settlement and correction evidence, customer-credit balances, applied settlement views, return inspector provenance and non-sellable custody. Receipt and inspection precede independent credit. Restocking uses the original captured cost. |

Sale confirmation serializes on customer and order before reserving the stock pools. Invoice, payment, credit and correction mutations lock the customer before their finance records. Dispatch serializes planning, checks current site and pack authority, locks participating order lines and the deterministic inventory pool set, then writes custody and stock together. Return receipt checks source and destination scope, locks the return and source order, then posts to locked stock pools. Committed confirmations, picks, settlements and stock operations use stored command identities. Credit approval and physical receipt each have a separate atomic transition.

Failed shipments retain held custody for Phase 3.0-D. Ambiguous historical items may be read and need reconciliation before new value-sensitive actions. Damaged return valuation and disposal remain held. Cash refunds require a separate workflow. The one-warehouse EGP academic scope and the existing B0-E01–E03 holds remain in force.

## Handover

Candidate SHA-256 `808d3e40e73a3caa471352cb684c649c011aecf3349aa8f24b4cd734522d610e`. The local package path is in `artifacts/phase30c/candidate-package.txt`. See the [acceptance matrix](DISTRIBUMIND_PHASE3_0C_ACCEPTANCE.md), [owner-approved decisions](DISTRIBUMIND_PHASE3_0C_DECISIONS.md), and [persistent checkpoint](DISTRIBUMIND_PHASE3_0C_PROGRESS.md).

Operational acceptance passed on 13 December 2026 Cairo. The verified V39 package is healthy in normal mode, Flyway was disabled for the post-activation restart, and the owner verified a fresh sign-in and authorized read. The reconciliation comparison found no business-data changes. Scoped exceptions remain enforced and AI remains disabled. Use the final V36 recovery archive and matching package only through the recovery runbook. Preserve and reconcile any V39 writes before a future V36 recovery. [Operational reconciliation and recovery](DISTRIBUMIND_PHASE3_0C_RECONCILIATION_REPORT.md#normal-v39-final-operational-acceptance).
