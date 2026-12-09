# Phase 3.0-A acceptance evidence

Status reflects reproduced execution. A partial check is described in the evidence column while its full criterion remains open.

| ID | Criterion | Result | Evidence |
|---|---|---|---|
| 1 | Assigned manager reads warehouse | PASS | warehouse_api.py authenticated list, site stock and two distinct managers |
| 2 | Peer list, detail, mutation isolation | PASS | Guarded API directory/stock, peer receipt create/detail denial, zero peer counts, peer browser and transfer checks. |
| 3 | Shared manager only through explicit assignments | PASS | warehouse_api.py explicitly adds successive primary terms and asserts zero, one and two visible sites. |
| 4 | Unassigned account cannot execute | PASS | Unassigned browser order and receipt lists empty. Peer site receipt create and unauthorized delivery mutation denied. |
| 5 | Admin lacks implicit posting | PASS | Guarded API Admin receipt attempt returned 403. |
| 6 | Combined roles remain scoped | PASS | Purchasing plus Manager self-approval denied. Warehouse plus Finance peer transfer denied. Unassigned coordinator plus driver denied. |
| 7 | Self-approval denied | PASS | Original PO and allocation amendment rejected requester-as-reviewer. |
| 8 | Valid independent approval | PASS | Commercial approval and receiving amendment succeeded with separate manager. |
| 9 | Material change invalidates approval | PASS | Additional posted receipt invalidated pending allocation amendment. |
| 10 | Duplicate/concurrent approval execution | PASS | Two adjustments raced under distinct DB transactions with one successful post and one conflict. Replays and stale stock rejected. Receipt cap race also passed. |
| 11 | Revocation effective under existing JWT | PASS | Existing staff token received 404 and empty directory after revocation. |
| 12 | Concurrent primary manager assignment | PASS | Two HTTP replacements with one expected assignment yielded one success, one conflict, one current primary. |
| 13 | Transfer source/destination separation | PASS | Guarded API uses independent source/destination primaries, separate staff, a multi-site combined-role member and unrelated peer. Reciprocal commands, replay, live revocation and scoped ledger verified. |
| 14 | Purchasing, sales, finance workflows | PASS | Browser Purchasing, receiving and inventory workflow, plus SalesWorkflowPostgresIntegrationTest with ordering, payments, credit, return and delivery. |
| 15 | Dashboard totals, counts, pagination | PASS | Scope before authenticated receipt/ledger pagination. Warehouse dashboard 403 and Purchasing demand aggregate excludes peer quantity 971. |
| 16 | Reports/exports | PASS | Scoped demand, stockout, forecast and turnover read checks. No existing CSV/XLSX warehouse export surfaced in Phase 3.0-A endpoint catalogue. |
| 17 | AI payload/output sentinel isolation | PASS | Captured loopback demand payload and echoed response exclude peer sentinel; assistant mock excludes peer saved scenario facts. |
| 18 | Assistant history on permission loss | PASS | Assistant PostgreSQL test retained original session authority but downgraded DB role; list/history/send withheld privileged conversation. |
| 19 | Legacy records and role grants survive | PASS | Flyway V23 populated upgrade compares old columns and grants. Legacy receipt fixture preserved four received and three accepted, null plan reference and approved six-unit remainder. |
| 20 | Coordinator/driver separation | PASS | Authenticated coordinator/assigned driver separation, wrong-role 403 and unrelated combined actor 404. |
| 21 | Fresh and populated PostgreSQL upgrade | PASS | Fresh Docker PostgreSQL 16 Flyway V1 through V32 with Hibernate validation and populated V23 through V32 migration snapshot comparison. Native PostgreSQL 17 applied V29 through V32 successfully. |
| 22 | Phase 2.1 regressions | PASS | Remediation offline Maven PostgreSQL regression passed 37/37 with 0 failures, errors or skips. See Backend/target/phase30a-remediation-final.log. |

The isolated receiving harness also exercised a split of 4 and 6 units, one winner when racing two receipts of 3 against 4, one remaining unit, a site-filtered receipt page, denied Purchasing posting, and a superseding default allocation of the six outstanding units.

### Browser and build evidence

- PASS. Headless Chrome against the disposable backend with real signed role sessions. Admin configured and activated the warehouse. Purchasing encountered the expected missing-assignment guidance, received membership, created a PO and submitted the default allocation. Independent Manager approved. Staff posted three units and saw three in both on-hand and the ledger. Peer saw empty lists and received HTTP 404 on direct PO access. Capture filenames appear in the handover.
- PASS. Focused Docker inventory and assistant tests executed 18 checks. No failures, errors or skips. Mock demand exercised via actual Spring HTTP against a local echo provider.


## Final remediation acceptance

| ID | Criterion | Result | Reproduced evidence |
|---|---|---|---|
| C01 | Weight, volume, simultaneous exceedance, equality and within both limits | PASS | SalesWorkflowPostgresIntegrationTest verifies each one-dimensional failure, simultaneous failure, and equality. Native authenticated API verifies a strict within-limit dispatch. |
| C02 | Missing and incompatible measurements, with no zero default | PASS | PostgreSQL integration rejects missing vehicle volume, lb and unverified product measurements. V33 constraints reject verified null/nonpositive dimensions and nonpositive vehicle volume. Fresh and populated upgrade leaves legacy vehicle volume null and product verification false. |
| C03 | No role, setting, request or browser override bypass | PASS | Admin and Manager-only HTTP 403. Assigned Manager/coordinator received 409 despite legacy setting enabled and supplied override reason and limit fields. Browser showed Manager view only, no override input and actionable coordinator error. |
| C04 | Capacity edit before dispatch and no partial updates | PASS | Guarded fixture changed capacity under a held PostgreSQL row lock. Dispatch observed the committed lower capacity and kept status assigned and stop volume null. |
| C05 | Reciprocal transfer authorization and revocation | PASS | Guarded API, separate primaries plus staff, combined-role membership, peer denial, local movement counts, direct-post hold, revocation under existing JWT, one posting per step. |
| C06 | PO approval, receipt and assignment concurrency | PASS | Two approvals raced a receipt. One side won without stale approval or duplicated posting. Revocation raced a receipt and remaining quantity matched the single allowed outcome. Existing two-draft cap and primary replacement races also passed. This is bounded coverage, not a claim about all possible database deadlocks. |
| C07 | Fresh and populated V33 migrations and historical measurements | PASS | Fresh Testcontainers Flyway, populated migration comparison and guarded PostgreSQL 17 V32-to-V33 application; diagnostics executed in a read-only transaction and rolled back. |
| C08 | Final backend, frontend, report/AI and browser regression | PASS | Maven 37/37; npm lint and production build; authenticated V33 API including mock AI and report sentinel, and Chrome receiving plus dispatch refusal. |
| C09 | Owner operational record reconciliation and rollout sign-off | BLOCKED | Owner-controlled action on verified measurements, warehouse assignments and in-flight exceptions. Read-only diagnostics passed on disposable data. No operational records examined or modified. |

## Final acceptance on the configured Cairo snapshot

| ID | Requirement | Result | Evidence |
|---|---|---|---|
| F01 | Operational V33, service health and owner setup | PASS | Read-only SQL verified Cairo active with eligible DistribuMind Warehouse primary, DistribuMind Purchase Purchasing member and Development Warehouse receiving member. Giza and Dev Test stayed held. Backend UP, frontend HTTP 200. |
| F02 | Cairo authority, inventory endpoints and independent reviewer | PASS | Owner opened New Purchase Order as Purchasing without saving. Live read-only scope queries found the three valid terms and two independent eligible Managers. Live anonymous site, stock and ledger requests were refused. Real authenticated member and peer requests were made on the configured clone, where Cairo stock and sorted ledger worked and Giza peer results excluded Cairo. |
| F03 | PO, allocation, eligibility and independent approval | PASS | Connected Chrome workflow on the configured copy saved a ten-unit PO, allocated to Cairo and used a separate Manager to approve. Direct API denied missing allocation, quantity 11, wrong site and receipt before approval. Self-approval failed both with Purchasing alone and with an additional Manager role on the isolated account. Duplicate approval failed. |
| F04 | Partial receipt and protected stock mutations | PASS | Cairo receiver used the browser to post three units. API confirmed PARTIALLY_RECEIVED, seven outstanding, balance +3 and exactly one +3 movement with matching receipt ID. Purchasing, Giza peer, duplicate receipt and excess receipt requests were denied. Browser showed balance and ledger. |
| F05 | Operational integrity and scope | PASS | Fifty-three existing-column fingerprints matched before and after testing. Archive was created read-only and all business posts used the isolated clone. No schema or release change. |
| F06 | Dispatch release | NOT RUN on operational data | Prior V33 controlled safety evidence remains valid. Operational dispatch stays unavailable until real measurements, capacities, and scoped coordinator and driver are verified. |
| F07 | Exact final Git checkpoint | PASS for preparation | 85 intended files, comprising 83 implementation paths and two subsequent closure reports. Empty index and clean whitespace check. No staging or commit authorized. |

The first browser connection was refused because the dedicated debugger did not start with a usable profile path. A fresh headless session with its own absolute profile resolved the setup issue. No application defect was found and no operational package was replaced.
