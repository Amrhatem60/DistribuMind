# DistribuMind Phase 3 database design

[Shared evidence](DISTRIBUMIND_FULL_BUSINESS_AUDIT.md) · [Ownership and API](DISTRIBUMIND_PHASE3_ARCHITECTURE_BLUEPRINT.md). Proposed logical model. Migration names below denote sequence only.

## V1–V28 baseline

| Versions | Schema role | Phase 3 concern |
|---|---|---|
| V1–V5, V9 | SKU, category, unit, supplier, PO, receipt, warehouse, catalog constraints | Stable IDs and foreign keys; product conversions, warehouse work ownership and corrected receipt lineage missing. |
| V6–V8, V12, V15, V23 | Ledger, balances, transfers, reorder, reservations, cost knowledge and sequence constraints, transit stage, reorder targets | Current quantity is warehouse projection. Retain existing source references, quantity checks and unknown-cost flags. Reconcile legacy direct transfers before requiring staged custody. |
| V10, V13, V26–V27 | Identity, users/roles, sessions, audit/notifications, profile, coordinator and registration windows | Scope is a new relationship. Retain explicit V26 role grants and identity history. |
| V11, V14, V16–V22 | Commerce, documents, deliveries/returns, settings/idempotency, accepted receipts, price-list provenance, unknown issue cost, allocation snapshot, outcomes and result provenance | Distinguish technical posting history from later finance policy. Keep credit notes' reporting dates where available, label partial historical reconstruction. |
| V24–V25, V28 | Assistant conversations/messages/requests and durable usage/provenance | Scope retrieval and keep owner/lease guarantees. Legacy unknown provenance remains unknown. |

## Proposed entities, keys and constraints

| Owner | Model and cardinality | Constraints and access paths |
|---|---|---|
| Identity and warehouse | Warehouse 1:N `warehouse_membership` N:1 User, 1:N `warehouse_manager_term`; membership 1:N `delegation`; warehouse 1:N `work_item`, item 1:N action/assignment events | One active primary term per operational warehouse. Validate active manager eligibility on activation with term overlap prevention. Composite scope indexes user/warehouse/action/effective interval. Queue index warehouse/status/priority/due date/id. Approval actor differs from requester under action policy. |
| Inventory | Product 1:N versioned `uom_conversion`; Product/Warehouse 1:N `stock_bucket`; optional lot/source receipt, condition and expiry; one `inventory_operation` with N immutable entries; entry may reference prior entry | Positive decimal base quantity with immutable conversion snapshot. Stable operation token plus unique source event/line/component. Keep inventory position and value in synchronized projections. Distinguish available, reserved, quarantined and in-transit quantities. An entry cannot compensate more than remaining original posting, even concurrently. |
| Procurement | PO line 1:N receipt lines, receipt line 1:N correction and supplier-return lines; correction 1:N dependent-resolution evidence | Track received/accepted/rejected/net accepted separately; positive quantities, reasons and original references. Keep independent supplier-credit reconciliation references even without AP. Index PO line and correction source, warehouse/state/due. |
| Sales and transfer | Order item 1:N allocation/reservation records, possible dated supply reference; shipment 1:N shipment lines, line N:1 reservation; transfer 1:N transit lines and receiving events | Stable supply and promise IDs, approved customer consent version. Enforce sum reserved ≤ eligible sellable, sum dated promises ≤ confirmed dated supply, sum issued ≤ reserved under transaction. Transit unresolved difference remains visible and linked. |
| Delivery | Shipment lines → delivery stop assignments; stop 1:N attempts and custody events; vehicle/driver 1:N bookings; trip 1:N cost records | Unique attempt ordinal per stop, replay-safe proof reference, valid timezone and duration. Half-open intervals prevent overlap for active bookings/maintenance using approved DB range constraints or resource locks. Index driver/vehicle/time, stop/shipment and proof history. |
| Finance | Invoice 1:N lines and financial events, payment 1:N allocation events and unapplied balance, linked reversal/credit/refund references; versioned cost and rate assumptions | Amounts and currency use precise decimals. Positive allocations, immutable effective dates and row constraints while locking payment and invoice. Never project zero for unknown captured cost. Historical balance derives from event cutoffs with recorded and effective dates. |
| Intelligence | Product/warehouse/day demand observations, forecast/simulation runs with immutable snapshots, metric catalog version, materialized authorized read projections, context audit links | Observation validity flags, time cutoff and method/version, no duplicate series key. Versioned results reference scenario/run plus assumptions and provenance. Warehouse indexes before read-paging. Qualified refresh watermark. |

```mermaid
erDiagram
  WAREHOUSE ||--o{ MEMBERSHIP : scopes
  USER ||--o{ MEMBERSHIP : holds
  WAREHOUSE ||--o{ MANAGER_TERM : assigns
  WAREHOUSE ||--o{ WORK_ITEM : owns
  WORK_ITEM ||--o{ WORK_EVENT : records
  PURCHASE_ORDER_LINE ||--o{ RECEIPT_LINE : receives
  RECEIPT_LINE ||--o{ RECEIPT_CORRECTION : links
  INVENTORY_OPERATION ||--|{ STOCK_ENTRY : posts
  WAREHOUSE ||--o{ STOCK_BUCKET : contains
  SALES_ORDER_LINE ||--o{ RESERVATION : commits
  RESERVATION ||--o{ SHIPMENT_LINE : consumes
  DELIVERY_STOP ||--o{ DELIVERY_ATTEMPT : records
  DELIVERY_STOP ||--o{ CUSTODY_EVENT : reconciles
  INVOICE ||--o{ ALLOCATION : reduces
  PAYMENT ||--o{ ALLOCATION : applies
```

## Transactions and history

Use PostgreSQL transact-and-lock boundaries across affected business sets. Establish a global lock order during implementation and prove cyclic paths cannot deadlock indefinitely. Candidate order is aggregate/idempotency claims, shared customer serialization for credit-sensitive mutations, ordered warehouse/product/supply locks for reserve/issue, and ordered payment/invoice locks for settlement. Audit writes commit with postings. Read models and AI can consume post-commit events with replay checkpoints. Service retries return stored exact outcomes for identical operation keys, reject mismatched payload and reconcile unknown client outcomes after timeout. Declare nullable known/unknown cost, value precision and rounding policy. Warehouse weighted average applies per approved pool, with immutable captured issue value and separately approved adjustments.

## Forward migration plan

1. Rehearse V1–V28 and populated V23→V28 with historical fixtures before proposed changes. Capture identifiers, explicit role grants, balances/valuation completeness, open transit/return, invoices, and assistant history.
2. Add nullable assignment history and work scope, then populate only verified assignments. Mark legacy unassigned and preserve read access for authorized oversight. Enable scoped writes after reconciliation and policy sign-off.
3. Add operation/custody/approved correction records and dual-read projections. Classify direct legacy transfers and open transit through actual ledger links. Preserve unresolvable quantities/costs as explicit exceptions without creating duplicate events.
4. Introduce fulfilment lines, attempts and booking scheduling. Classify old posted fulfilments as historical issued with unknown pick/pack times. Preserve failed stops as historical outcomes; establish recovery custody only using verified evidence.
5. Add dated AR/cost snapshots and approved correction/refund paths. Maintain old invoice IDs/terms and amount lineage. Rebuild downstream views and match against independent reconciliation totals.
6. Validate and then enforce complete constraints, keep a forward disable/compatibility switch for failure recovery. Forecast/run tables and KPI projections follow stable operational events. No inference of lost cost, terms, roles or geography. Re-evaluate indexes against realistic cardinalities and use isolated upgrade, concurrency and regression gates.

