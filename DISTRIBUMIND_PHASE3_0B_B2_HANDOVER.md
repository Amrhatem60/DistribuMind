# Phase 3.0-B2 handover

## Lifecycle and custody

V35 extends the existing transfer aggregate. New requests enter DRAFT at revision 1. The normal path is DRAFT → RESERVED → RELEASED → IN_TRANSIT → RECEIVED → CLOSED. RECEIVED means no custody remains, including units disposed of through approved resolution. CLOSED requires explicit reconciliation sign-off. Before dispatch, source primary staff can cancel with a recorded reason. Revising quantities or notes before dispatch releases any stock reservation, increments the revision, and requires a new independent release. Changing the source, destination or product set uses cancellation and a new request.

Transfer reservations share available stock with sales. A distinct B1 reservation source and transfer line identify their ownership. Dispatch uses one shipment, consumes the reservations and establishes custody from exact B1 issue operations. PostgreSQL validates the source, item, warehouse, quantity and value of each dispatch operation. The source actor records the named custodian and handover evidence. Partial receipts consume only eligible custody, credit accepted units at the allocated transit value and leave the final rounding residual with the last eligible quantity. Damaged, rejected, short, missing and unverified units remain traceable in custody. Their quantity and value stay unavailable for ordinary receipt while the discrepancy is open.

## Authorization

| Action | Authority and evidence |
|---|---|
| Request | Assigned source warehouse operator or destination primary, with an operational counterpart warehouse. |
| Reserve and dispatch | Assigned source operator. Dispatch revalidates the approved revision and payload, requester and approver eligibility, exact reservation, named custody and handover. |
| Release, cancel and close | Source primary. Release excludes the requester, including combined-role accounts. Closure requires sign-off and reconciled quantity, value and custody. |
| Receive and investigate | Destination operator receives. A source or destination operator can report a discrepancy with quantity, location and evidence. |
| Resolve | An eligible site operator proposes verified receipt, return to source, or recognized loss/damage disposition. Distinct source and destination primaries confirm independently from the proposer. A nominated active independent Finance reviewer approves value-changing loss. A warehouse operator then posts the supported disposition for the responsible site. |

Verified receipt and return post sellable stock through B1. Approved loss releases the recorded quantity and carrying value from custody through the immutable resolution event. It creates no second warehouse debit. Finance views are limited to transfers with a nominated review. Finance role by itself grants no warehouse authority. An individual discrepancy is resolved in full. Smaller independently observed quantities can be recorded as separate cases.

## Locking, availability and reporting

Commands lock the transfer aggregate, related approval participants where applicable, and current warehouse authority. Stock effects use B1’s sorted warehouse/product pool locks. The aggregate serializes reservation, dispatch, custody, receipt and resolution. Transfer command identity and payload persist atomically with B1 effects, custody history and audit. Exact replay is authorized again and returns the current projection without reposting. The B1 outer transaction retry handles the supported transient PostgreSQL states.

Warehouse and in-transit inventory values are presented separately. Complete company value is their sum. Unsupported historical transit suppresses the complete total, while known values remain available. No transit or discrepancy stock is reserved or sold.

## Legacy compatibility and verification

Historical transfers remain readable. Direct completion, staged completion, open legacy transfer, dispatched transfer with supported source value, and dispatched transfer with ambiguous evidence are classified individually. No historical reservations, release or custody evidence were inferred. V34 outgoing value can support valuation investigation, while a missing independently verified custody chain still holds receipt. There is no adoption command for undocumented legacy custody.

V35 is forward-only. Before any future activation, rehearse a fresh approved backup and preserve all records. Hold writes and reconcile post-cutoff operations before considering restore. Test runs use disposable PostgreSQL 16. Provide the retained snapshot and fingerprint Maven properties from the B1 handover to run the V33→V34→V35 rehearsal. Use the existing Docker Linux pipe setting and API 1.44 override on this host. After offline Maven package, run the guarded browser and API launcher from the repository root:

```text
python -B verification/phase30b/transfer_smoke.py
```

It verifies the packaged V35 migration, binds dedicated loopback ports, runs real sign-ins with synthetic fixtures, and stops the temporary processes and database it created. If Docker is stopped, set `B2_NATIVE_PG_BIN` to a verified standalone PostgreSQL 16 binary directory. For a server-only bundle, set `B2_NATIVE_PG_CLIENT_BIN` separately to the existing compatible CLI directory. The launcher verifies the version, generated data path, local port and fixture identity before any writes. The resume used a checksum-verified compact PostgreSQL 16.16 server. [Maven Central package](https://central.sonatype.com/artifact/io.zonky.test.postgres/embedded-postgres-binaries-windows-amd64/16.16.0)

Actual evidence is in the [B2 matrix](DISTRIBUMIND_PHASE3_0B_TEST_MATRIX.md) and [persistent checkpoint](DISTRIBUMIND_PHASE3_0B_PROGRESS.md). B0-E01–E03 and operational activation remain held. B3 corrections, replacement and reopening, and B4 rollout acceptance remain separately gated.
