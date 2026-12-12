# Phase 3.0-B1 handover

## Valuation and historical compatibility

Flyway V34 links an append-only inventory operation to each new physical movement in the existing stock ledger. The journal uses a stable operation ID and a unique source document, line and event. PostgreSQL checks the movement link in both directions and blocks edits, deletion and truncation of posted records. The same transaction covers reservation changes, balance, source document changes and audit.

The authoritative warehouse/product carrying value uses EGP with six decimal places. Proportional issues round HALF_UP, leave the residue in the pool and capture the full remaining amount on depletion. Complete balances publish carrying value and average. Incomplete balances publish the supported subtotal and a hold reason. Stock movement and fulfilment cost columns from V33 remain readable. New fulfilments link to the exact operation. Returns use original fulfilment value and quantity with cumulative rounding for partial returns, or captured legacy unit cost when available. The existing transfer receive action carries the linked outgoing value into the destination average. Legacy dispatches missing that value are held.

Newly migrated positive pools remain pending opening. B0-E01–E03 stay open. The five recorded units, the original receipt and movement, and the 61.728000 EGP internal evidence are preserved. Opening is disabled by default through `inventory.opening.enabled=false`. If separately enabled for an authorized environment, a warehouse primary submits evidence with reconciliation and Finance cutoff references. Independent Finance approval rechecks quantity, reservations, base unit and cutoff against history under the pool lock. This reference-based workflow requires authentic external evidence and does not determine bill or period status on its own.

## Writer and lock graph

| Path | Order and compatibility |
|---|---|
| Receipts | Receipt → PO → live site/approved allocation → sorted pool keys. Accepted units only enter stock. |
| Existing staged transfer | Transfer aggregate → independent review participants and source site, or receiving site → sorted pool keys. One captured value spans both legs. Existing authorization and direct-post hold remain. |
| Sales reservation and fulfilment | Order → commercial customer/site or live warehouse authorization → document sequence where required → order items sorted by product and ID → pool keys. Reservation operations affect only reserved quantity. Fulfilment validates the supplied order version, persists the original request version and checks it during replay after live authorization. Older clients omitting this optional version retain sequential fulfillment semantics. |
| Sales return | Live recorded site guards → return aggregate → sales order → sorted order items → sorted pool keys. Only restockable units enter stock. Sales, Finance credit and original fulfilment records retain their historical values. |
| Adjustment and opening | Approval participant guards precede affected warehouse guards. Adjustment locks stock before validating the requested version. Opening rechecks the frozen pool evidence under that lock. |

Pool keys are ordered consistently by warehouse and product. A transaction-scoped advisory lock serializes observations of an absent pool during an adjustment review with first posting to that pool. Posting creates the balance with a unique-key upsert and then locks the row. Journal append enforces payload equality on replay and unique source events under competing identities. The transaction retry advisor restarts the whole outer transaction for PostgreSQL 40001 or 40P01, with three total attempts. An already-started caller transaction is left to its owner.

Scoped inventory views expose completeness and a known-value subtotal. Sales-only availability stays quantity-only. Existing dashboards, profitability and scenario reads consume the authoritative value or exact captured issue when available and preserve missing-cost semantics.

## Verification and safe resume

Run the offline Backend Maven suite with disposable PostgreSQL 16. On this system Docker Desktop required the Linux named pipe `npipe:////./pipe/dockerDesktopLinuxEngine` and Maven argument `-Dapi.version=1.44`. Provide `-Db1.snapshot=../artifacts/phase30a-final-acceptance/20261209T185211Z-101aba/configured-v33.dump` and `-Db1.baseline=../artifacts/phase30b-b0/configured-v33/reconciliation.jsonl` to enable the populated rehearsal. It verifies the archive checksum, validates V33, applies V34 and compares original columns to the B0 fingerprints. Run Frontend `npm.cmd run lint`, `npm.cmd test` and `npm.cmd run build`. Keep outputs under ignored `artifacts/phase30b-b1/`.

The older historical hash discrepancy is confined to `products`. Its hash matches when `dispatch_dimensions_verified` is excluded, as required by the old Phase 3.0-A comparison. The B1 rehearsal compares all V33 columns, including that field, against the B0 full-column hashes prior to and after V34. No difference was reproduced on those retained records.

V34 activation is forward-only. Preserve the verified pre-activation backup. If activation fails, stop affected writes and reconcile any post-cutoff activity before considering a restore. An older writer cannot be paired with the V34 stock ledger because new movements require a journal link. Normal B1 business postings use current transaction time. Backdated postings and independent external period verification remain unavailable in this package.

See the [test matrix](DISTRIBUMIND_PHASE3_0B_TEST_MATRIX.md) and [checkpoint](DISTRIBUMIND_PHASE3_0B_PROGRESS.md) for exact evidence. B2 custody and partial transfer receipt, B3 receipt correction and reopening, and B4 rollout acceptance remain separate. Operational activation needs a fresh reconciliation, signed Finance cutoff and separate approval.
