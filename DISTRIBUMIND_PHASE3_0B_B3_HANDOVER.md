# Phase 3.0-B3 handover

## Correction and procurement workflow

1. An assigned warehouse operator opens a posted Goods Receipt and chooses **Corrections and custody**. Submit one original line per case with the incorrectly recorded accepted and/or rejected quantities, the source reference and reason, and the nominated independent Finance reviewer.
2. The current primary manager for the recorded warehouse verifies the exact line, unit, quantities and supporting evidence. The applicant and nominated Finance reviewer cannot perform that verification.
3. Finance opens **Purchase Orders → Procurement reviews**. The nominated reviewer records external obligation and period evidence, the admissible window and expiry, and approves original-value compensation when accepted stock changes. Missing, matched, disputed, expired or unsupported evidence holds the case. Finance can reject or escalate, and the requester can submit a fresh revision when new verification is needed.
4. The warehouse posts only after live reviewer, assignment, receipt and allocation provenance, period and dependency checks. An accepted reversal debits original captured value through the existing B1 operation and movement ledger. A rejected-only correction adjusts the receipt and custody record without sellable movement. Physical handover of correctly rejected goods is a separately confirmed custody disposition. It preserves the fact of receipt.
5. Purchasing opens **Reconcile receiving** to request new receiving allocations or evidence the close of a remainder. An independent Manager opens **Review receiving plan** and approves the exact proposal. A correction leaves consumed quota unchanged. Reopening requires a surviving commitment, new authority and current site coverage. Cancelled commitments use a separate approved PO. A draft replacement link takes a source line, arrangement and independent Finance review. A free replacement has zero commercial price and separately evidenced carrying cost. An approved paid replacement represents an incremental commitment.

## Persistence and locks

V36 adds correction cases, append-only command and compensation history, rejected custody/dispositions, procurement totals, and immutable receiving reconciliation evidence. Existing receipt lines gain nullable observation and UOM fields. Legacy rows with missing custody remain visible and held. Existing approvals and original receipt/PO rows are preserved by migration. A catalogue unit change invalidates the pending case. For historical receipts without a captured unit, the independent warehouse review must attest the source document and recorded quantity and unit.

The writer order is receipt → PO → case → sorted participants → warehouse guard → existing B1 pool. Reallocation locks the PO and reads receipt facts without taking receipt row locks. Replacement validation locks affected PO rows in sorted order. Finance evidence is bound to the case revision and the immutable review event. Commands use durable UUID identities, compare actor and payload on replay, and return a currently authorized view. Posting writes procurement compensation, custody effects, B1 journal, balance, command outcome and audit in one transaction. Independent Finance reviews record external evidence. The application does not adjudicate supplier payments or reporting periods.

The journal uses `compensates_id` to link the original operation. The variance removes six-decimal cumulative value from the same SKU and warehouse. Pool activity after the original posting is treated conservatively as a dependency when the system cannot establish safe lineage. An expired approval or unavailable custody never creates a stock effect. A free replacement's acquisition value comes from the verified Finance cost rather than from the commercial zero-price line.

## Isolated verification and operational holds

Use retained PostgreSQL 16.16 server and matching CLI binaries from `artifacts/phase30b-b2/portable-pg16/`. The native suite launcher verifies the exact data directory, user, database and loopback listener before opening an isolated database per test class. Ordinary integration runs still default to Testcontainers. The browser launcher uses a separate database and loopback URLs, synthetic identities, packaged V36 byte comparison and a fresh frontend build. Both launchers stop the services they create.

```text
python -B verification/phase30b/run_b3_regression.py
python -B verification/phase30b/receipt_correction_smoke.py
```

Set `B3_NATIVE_PG_BIN` and `B3_NATIVE_PG_CLIENT_BIN` to the verified PostgreSQL 16.16 server and matching client directories, respectively. Set `B3_MAVEN_REPO` to the existing Maven dependency cache and `B3_BROWSER=1` to include Chrome. Run Frontend `npm.cmd run lint`, `npm.cmd test`, and `npm.cmd run build`. See the [acceptance matrix](DISTRIBUMIND_PHASE3_0B_TEST_MATRIX.md#b3-proposed-acceptance) and [execution checkpoint](DISTRIBUMIND_PHASE3_0B_PROGRESS.md#b3-execution--2026-12-12--in-progress) for the current results and artifact paths.

B0-E01 opening/cutoff, B0-E02 external supplier/period evidence, B0-E03 legacy receiving provenance, and unsupported historical in-transit custody stay open. An unverified rejected-custody record remains outside sellable stock, handover and automatic correction. External evidence needs a verified operational review/revocation process before activation. V33 operational deployment is outside this package. B4 and Phase 3.0-C require separate authorization.

## Verified release evidence · 2026-12-12

**B3 VERIFIED on isolated PostgreSQL 16.16.** Packaged backend SHA-256 `12a234584d8d25dd838abcd9f44bc380fe3804cf864569683b6e00688c91ef25`. The packaged V36 bytes matched the source migration. Full offline backend 61 passed, including 32 inventory integration, with zero failures/errors/skips. The focused migration rollback and stock-writer contention reruns each passed 1 test, zero failures/errors/skips. Frontend lint, 6 tests without failures/skips, and production build passed.

The packaged V36 release passed fresh initialization, authenticated B3 API/Chrome correction from submission to posted history, browser approval and Finance hold, and B2 transfer reservation/release, 38+2 receiving, discrepancy resolution and closure. The focused split retained A10/B40 from A60/B40 after compensating 10 of 50 posted, with commercial outstanding 60 and revoked-assignment replay denied. Retained V33→V34→V35→V36 preserved the original fingerprints and pre-existing journal. A failed isolated V36 transaction preserved V35 and the subsequent migration passed.

See the [executed acceptance matrix](DISTRIBUMIND_PHASE3_0B_TEST_MATRIX.md#b3-executed-acceptance--2026-12-12), local `artifacts/phase30b-b3/b3-change-manifest.txt`, and `artifacts/phase30b-b3/smoke-838eeace4b/correction-history.png`. The full native launcher can add packaging with `B3_BUILD_RELEASE=1`, or select a focused `-Dtest` value using `B3_TEST_FILTER`. The smoke launcher supports `B3_ALLOC_ONLY=1` to reproduce the isolated split proof.
