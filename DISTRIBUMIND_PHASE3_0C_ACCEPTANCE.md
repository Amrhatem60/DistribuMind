# Phase 3.0-C acceptance

Tests use disposable PostgreSQL and isolated application instances. An implementation status requires actual supporting evidence to advance to VERIFIED.

| Gate | Result and evidence |
|---|---|
| 1 · Reservation ownership | VERIFIED. Two 80-unit sales commitments competed for 100 and only one reserved stock. Reservation-disabled confirmation failed. B inventory integration exercised transfer-versus-sales competition and release. |
| 2 · Credit and prepayment | VERIFIED. EGP 80,000 exposure plus 30,000 against 100,000 required an approved ceiling of 110,000. Tests covered competing credit confirmations, same prepaid funds used once, cancellation release and partial invoice settlement with the unspent amount still earmarked. |
| 3 · Independent approval | VERIFIED. PostgreSQL cases covered expiry, missing Finance authority, same-actor denial, changed exposure, revised draft rejection and successful exact replay without a second commitment. |
| 4 · Pick, pack and remainder | VERIFIED. Picking and packing kept on-hand unchanged. The shortage case retained the dispatched quantity and released only the unshipped 30 on short closure. |
| 5 · Dispatch and valuation | VERIFIED. Dispatching 50 of 80 reserved from 100 left 50 physical, 30 reserved and 20 available. Tests rejected excessive weight and volume, nonverified measurements and the former override setting without any issue. Replay and concurrent return receipt preserved stock and carrying value. |
| 6 · Billing eligibility | VERIFIED in PostgreSQL. Successful assigned-driver proof enabled invoice creation, pending or failed shipments were rejected, and duplicate billing was denied. |
| 7 · Payments and corrections | VERIFIED. EGP 12,000 received with 10,000 allocated left zero outstanding and 2,000 unapplied. A race accepted only one of two allocations. Independent approval posted the linked reversal while preserving original payment evidence. |
| 8 · Sellable return cost | VERIFIED for the original-cost fixture. Three sellable units from ten originally costing 120 restored 36 after the current WAC changed. Missing history was preserved by the populated upgrade. Unsupported sellable receipt has a fail-closed cost guard. |
| 9 · Custody and customer credit | VERIFIED. An approved 1,500 credit against 1,000 outstanding left 500 customer credit. Seven damaged units stayed outside sellable inventory. Replaying receipt and credit returned the saved result without new effects. A later 200 settlement left 300 credit. |
| 10 · Integrated acceptance | VERIFIED. Full backend and frontend checks, affected A/B controls, fresh V39, populated upgrade and authenticated browser passed. The transfer integration tests exercised transaction rollback and revoked access. Browser/API denied an unassigned warehouse peer with 404 and early invoicing with 409. |

Final package build `artifacts/phase30c/regression-89e3a4e24f/maven.log` ran 68 backend tests with zero failures, errors or skips. The selected approval/prepaid expansion in `regression-e0fc6d65c5/maven.log` ran 2/2 passing. Frontend lint/build passed and all six frontend tests passed. The completed populated V36-to-V39 comparison in `acceptance-5810720900/upgrade.json` matched 65 existing tables. Verification artifacts are private and ignored.

`acceptance-acbd71ef90/result.json` and `order-to-cash-return.png` record the browser pass on the final packaged V39 release. Browser actions included pick, pack, plan, assign, dispatch, assigned-driver delivery proof, invoice issue, partial payment allocation, return inspection and receipt, and independent Finance credit. Final evidence reconciled 53 physical, 30 reserved, 23 available and EGP 636 carrying value. EGP 1,200 payment and EGP 1,000 allocation left EGP 200 unapplied. The return issued EGP 60 customer credit. All five disposable test ports closed and no test PostgreSQL PID file remained.

## Normal V39 operational acceptance

| Gate | Evidence |
|---|---|
| Held activation and controlled hold release | VERIFIED. Flyway 39/39 succeeded. All 65 original-column fingerprints matched before and immediately after release. Backend health was UP, the frontend served four verified files, and anonymous warehouse access returned 401. |
| Fresh sign-in and authorized read | VERIFIED by owner in a fresh private session. The read-only follow-up matched all 64 original non-session table fingerprints and all 66 pre-existing auth rows. Exactly one refresh-token row was added. Retention was unchanged and all nine new business tables remained empty. |
| Scoped holds and AI | VERIFIED. B0-E01–E03, historical custody and receiving limits, unmet dispatch prerequisites, independent Finance correction rules, and warehouse scope remain in force. AI listener closed. Durability and denial tests remain reproducible with the isolated verification harness. |

Evidence is in the ignored `artifacts/phase30c-activation-rehearsal/operational-cutover/normal-operational-evidence.json` and `normal-auth-evidence.json`. The operational check used reads and the owner sign-in. Business transaction coverage comes from the retained isolated acceptance above.
