# DistribuMind Phase 3 implementation roadmap

[Audit and evidence](DISTRIBUMIND_FULL_BUSINESS_AUDIT.md) · [Feature requirements](DISTRIBUMIND_PHASE3_BUSINESS_REQUIREMENTS.md) · [Acceptance gates](DISTRIBUMIND_PHASE3_ACCEPTANCE_TEST_PLAN.md)

P0 is foundation, correctness or security, P1 operational value, P2 optional. Complexity is relative across packages and has no calendar estimate. Milestones require repeatable isolated evidence and a named approving owner.

| Phase | Features and priority | Dependencies and milestone | Complexity / major risk |
|---|---|---|---|
| 3.0 | P3-01 scope, P3-02 inventory/procurement, P3-03 fulfilment/commercial, P3-04 delivery custody (P0 foundation) | First enable explicit warehouse scope and audited authorization. Then reconcile valuation/transit and AR exposure. Then use staged fulfilment, booking and recovery. Pass A01,A02,A04–A10,A13,A14 before dependent releases. | High / inconsistent balances, bypass paths and legacy open records. |
| 3.1 | P3-05 warehouse organization and queues (P0 scope plus P1 delegation) | Core membership and permission gates first; add delegation and queues when actor assignments verified. Pass A01 on list/detail/command/export/AI. | Medium / wrong owners or lost visibility. |
| 3.2 | P3-06 multi-warehouse allocation (P0 integrity, P1 decision) | Reservation, scope, custody and customer consent before dated ATP and options. Pass A02/A03 across concurrent orders and uncertain data. | High / duplicate commitments and false promises. |
| 3.3 | P3-07 replenishment/inventory and supplier intelligence (P1; P2 EOQ) | Accurate physical/valuation events, then inventory position and thresholds; richer batch and classification behind validated input capture. | High / incomplete cost, lot and supplier samples. |
| 3.4 | P3-08 financial and commercial intelligence (P0 method correctness, P1 analysis, P2 CCC where supported) | Reconciled AR and inventory cost first. Finance approves dated assumptions and policy. Pass A07/A08/A11/A12. | High / confusing economic analysis with accounting or inventing AP. |
| 3.5 | P3-09 fleet and routing intelligence (P1; P2 optimizer) | Custody, scheduling, measurements and cost first. Use schematic fallback; compare manual/heuristic/optimizer with verified inputs. A09/A10. | High / route data quality, privacy, infeasible stops. |
| 3.6 | P3-10 forecasting and planning (P1; optional advanced model P2) | Reconciled demand timeline and observed stockout intervals. Baseline and walk-forward results first. Pass A12. | Medium/high / censored signals and leakage. |
| 3.7 | P3-11 advisory AI and scenarios (P0 scope/recovery, P1 expansion) | Authorized deterministic snapshots and formula versions. Begin in mock mode, prove structured output, A13. | Medium/high / unsupported explanation, scope exposure and provider cost. |

```mermaid
flowchart LR
    S[3.0 Scope and ledger] --> W[3.1 Organization]
    S --> V[3.0 Cost and custody]
    W --> A[3.2 Allocation]
    V --> A
    V --> I[3.3 Inventory and procurement]
    V --> F[3.4 Finance]
    V --> L[3.5 Logistics]
    I --> D[3.6 Forecasting]
    A --> AI[3.7 Decision support]
    F --> AI
    L --> AI
    D --> AI
```

## First implementation package for approval

P3-01 and narrowly scoped P3-02 discovery/reconciliation are first. Gather named warehouse owners, define endpoint-to-record scope, prove assignment-based authorization on receipts, transfers, stock and linked reads, and reconcile V28 baselines. Add independent approvals and a rollback-safe disabled rollout until isolation and lifecycle acceptance pass. Next resolve D01–D04 and handle transit and financial continuity before wider workflow expansion. Data capture and design can proceed in parallel where they have no dependency on unresolved calculation policy.

Exclude statutory general ledger, tax/e-invoicing, automatic operational AI, automatic multi-entity tenancy, live provider/routing procurement and unsourced service benchmarks from the approved demo backlog. Stage AP reconciliation/export before any full financial suite decision. Move solver, EOQ, complex forecasting and broad automation to future scope unless input quality and evaluation justify them.

