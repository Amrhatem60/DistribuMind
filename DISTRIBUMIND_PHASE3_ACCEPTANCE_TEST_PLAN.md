# DistribuMind Phase 3 acceptance test plan

The [Academic Release V1.0 roadmap](DISTRIBUMIND_ACADEMIC_RELEASE_ROADMAP.md) selects the academic acceptance journeys. Retain the security, authorization, transaction, numeric reconciliation and data-preservation checks for all selected workflows. The package-specific wider commercial tests below follow the [Commercial Release roadmap](DISTRIBUMIND_COMMERCIAL_READINESS_ROADMAP.md).

[Evidence and rule trace](DISTRIBUMIND_FULL_BUSINESS_AUDIT.md) · [Owner policy A01–A14](DISTRIBUMIND_BUSINESS_RULES_AND_POLICIES.md) · [Proposed requirements](DISTRIBUMIND_PHASE3_BUSINESS_REQUIREMENTS.md)

These are prospective checks. The audit performed static verification and independent calculation checks. Phase 2.1 runtime results are historical E02. Accepted Phase 3.0-A runtime results are recorded in its [test matrix](DISTRIBUMIND_PHASE3_0A_TEST_MATRIX.md). Executed B1?B4 isolated acceptance is in the [Phase 3.0-B matrix](DISTRIBUMIND_PHASE3_0B_TEST_MATRIX.md).

## Fixtures and expected evidence

Use synthetic or approved sanitized fixtures in isolated disposable PostgreSQL and service instances, with unique users across two warehouses and distinct roles. Use the accepted V33 schema as the populated baseline for the next phase, plus fresh and populated upgrade rehearsals. Retain V28 only where it supplies historical migration coverage. FastAPI uses token-protected mock or fixture failure modes. Use explicit instance/database guards and prove the browser points to the test Spring origin. Preserve test output, commit/tree, migration versions, fixture version, actors, request correlation and reconciliation results. Fixed clocks, business timezone and rates make formula tests repeatable. Unit-owned role/approval checks are supplemented with API tests through actual controller/service/repository and PostgreSQL constraints. Race cases synchronize attempts before the contested write and verify persisted side effects and disjoint actor state. Operational data restore/rollback behavior is proven in disposable tests.

| ID / Gates | Scenario, test levels and acceptance assertions |
|---|---|
| T01 / A01 | Two warehouses and distinct primary managers/staff; shared manager assigned explicitly; cross-warehouse denied for list, UUID detail, mutation, report/export and AI retrieval. Check scope during pagination, exclusions, empty results and unassigned legacy history. Multi-role and expired/revoked delegations remain bounded. Requester cannot self-approve with combined roles. Baseline roles stable after upgrade. Unit + PostgreSQL API + browser. |
| T02 / A02/A03 | Two simultaneous 80-unit requests against 100; no more than 100 reserved across both, replay same operation gives same response, changed payload conflicts. Cancel releases only remaining commitment. Stale optional ATP with shared dated source caps supply. Same source quantity not reserved in both transfer and customer plan. Draft/inactive/quarantined/expired stock excluded. Unit + transaction and API. |
| T03 / A04 | Receipt 100 physical, 80 accepted, 20 rejected; confirmed physical and net accepted remain independent. Concurrent posts avoid overreceipt, default tolerance off. Post simple receipt correction on 200 worth 2,400, remove 20×14 → 180 worth 2,120; original unchanged. Duplicate correction/over-reversal reject. Dependent issue or matched supplier liability routes to Finance and keeps COGS. Test PO closure approval, vendor return and observed count without posting. Validate stable SKU, positive compatible 2×24 conversion, historical factor and inactive master history. Unit + PostgreSQL + API + browser. |
| T04 / A06/A14 | Transfer reserves 40, dispatch leaves source reduced and destination unchanged, accept 38, 2 remain explicitly unresolved. Source authorization differs from destination. Replay, partial return, damaged acceptance, wrong site and legacy direct route behavior under cutover. With known source/destination costs reconcile carried issue/receipt and total value. Additional stock with unknown cost remains unknown. PostgreSQL + API + browser. |
| T05 / A05 | Confirm order with correct price tier/credit terms and serialized supply. Reserve 500 → pick 450 → pack 450 → dispatch 450 exactly once, remaining 50 separate with reason. Invalid outbound transitions reject. Control-transfer rule prevents early invoice where unearned; fail delivery therefore preserves posted items and routes to controlled reconciliation. Test customer consent and one final rounding remainder. Unit + API + browser. |
| T06 / A07/A08/A11 | Invoice EGP 1,000, allocate 600, approve credit 100 → outstanding 300. Handle unallocated cash only under approved policy, same-customer checks and duplicate allocations. Race two distinct payments against residual balance. Race confirmations near credit cap. Issuance moves exposure bucket; derive as-of for credit/allocation/void. Expired or self-issued override rejects. Return damage quarantined, delivered and invoice caps, duplicate restock denied; refund separate. Dated PV/NPV, real/nominal consistency, profitability with missing COGS, and cash without AP/opening. Unit + PostgreSQL + API + browser. |
| T07 / A09/A10 | Race vehicle and driver overlapping bookings; exactly one commits per resource, adjacency allowed, maintenance blocks, Cairo daylight transition display preserves actual instants. Reject load 3,100 kg on 3,000, incompatible volume, missing measures and any attempt to override hard capacity bounds. Failed attempt preserved and duplicate outcome rejected; verify new retry or return-to-quarantine, reconcile stop quantities and audit, no premature restock or debt reversal. Pure/coordinator/mixed roles checked independently. Unit + PostgreSQL + API + driver/coordinator browser. |
| T08 / A11/A12 | Independent decimal fixtures for inventory/finance/ATP and metrics. Demand train/test chronological cutoff, no leakage through transformations, align horizon, MAE/WAPE/bias examples and zero denominator, insufficient history fallback. Verify lead variability, min/max, annual dimension for EOQ, lot FEFO, missing historical inventory cost and same-scope ratios. Missing periods and zero observations distinct. Unit + snapshot integration. |
| T09 / A01/A13 | Browser in current Chrome, then approved browser/device matrix. Role-specific queue visibility, keyboard access/focus restoration, status message semantics, reflow and contrast. Rapid date/scope switch discards stale data, load/empty/failure/success states distinct, retry retains intended key, large paginated results scoped. Screen reader names and reduced motion verified. Browser + accessibility manual/automated. |
| T10 / A03/A11/A12 | Run each scenario with immutable baseline/input/formula version, assert operational tables and posted values stay identical. Compare alternative allocation, demand and supplier price, payment delay/discount, fuel, credit, lead time and safety stock. Unverified route data yields schematic; estimated values and unsupported fields labeled. Match independent PV/forecast calculations. API + read-only baseline hash on fixtures. |
| T11 / A13 | Mock assistant and standalone scenarios using role/warehouse filtered facts. Benign out-of-scope sentinel data never appears in payload or outputs. Validate malformed/unsupported metric references are rejected or visibly qualified. Owner and current permission rechecked for read/send/retry; timeout/retry/stale lease/deleted conversation/concurrent quota do not duplicate replies or undermine budgets. Provider absence leaves ERP usable. Spring/FastAPI integration + browser. |
| T12 / A14 | Fresh install and populated legacy upgrade, migrations forward-only. Compare identifiers, role grants, immutable costs, opening/transit/available balance, PO and invoice totals, payment links, delivery and historical usage. Explicit unknown states preserved. Restart halfway in disposable rehearsal, rerun, check scope activation/backout behavior with operation reconciliation. |

## Rule-to-test index

| Rule group | Cases |
|---|---|
| BR-WH-001–004, BR-SEC-001–002 | T01, T09, T12 |
| BR-MD-001–002 | T03, T12 |
| BR-INV-001–003, BR-INV-005 | T02, T03, T04, T12 |
| BR-INV-004/006, BR-PO-001–003 | T03 |
| BR-INV-007/008, BR-PO-004–006 | T03, T08, T10 |
| BR-SO-001, BR-ALLOC-001–003, BR-FUL-001–004 | T02, T05, T07, T10 |
| BR-PRICE-001/002, BR-CR-001/002, BR-FIN-001–009 | T05, T06, T08, T10 |
| BR-RET-001/002 | T06 |
| BR-LOG-001–006 | T07–T10 |
| BR-PLAN-001–003, BR-KPI-001/002 | T08–T10 |
| BR-AI-001–003 | T01, T09–T12 |

Run E02's existing integration contract checks first when implementation is authorized. Keep test outcomes separate from checklist status. A phase closes after critical scenarios, matrix denials and reconciliations pass, unresolved limitations are recorded and the owner accepts the release scope. Runtime test failures block the affected acceptance gate. Capture any approved difference from policy and add specific regression cases before release.

## Product extension acceptance gates

These prospective checks reference the [product backlog](DISTRIBUMIND_PRODUCT_REQUIREMENTS_BACKLOG.md). They do not replace T01?T12. Detailed fixtures and evidence requirements are finalized before each authorized phase.

| Package | Acceptance evidence |
|---|---|
| A Employee & Driver | Human application approval, qualification and renewal trace, table/card/profile and Kanban coverage, and account/role separation with denied peer records. |
| B Vehicle Compliance | Each approved ownership type, documented driver assignment and inspection history, ineligibility block, and internal-only certificate with independent approval where required. |
| C Business Documents | Verified event-derived numbering, role-safe generation/preview/export/bulk print and limited QR verification. Old print output keeps issued template and branding after settings change. Test approved Arabic and English layouts. |
| D Employee Cards | Measure vertical double-sided print, confirm release template and QR privacy, and demonstrate issue, revoke and replace without exposing a national identity number. |
| E Fleet | Verify independent availability/trip/movement/connectivity states, source labels, stale/offline behavior, playback and planned/actual comparison. Simulated tracking stays labeled. Live features depend on approved integration evidence. |
| F Advanced BI | Verify scope and reproducible calculations, economic assumptions and missing inputs, forecast holdout and validation, and KPI reconciliation across underlying records and exports. |
| G Optimization | Check benchmark solutions, hard constraints, reproducible snapshots, input units and recorded solver status for proven optimal, feasible, infeasible and unresolved runs. Assert AI explains the recorded result without inventing a solution or modifying constraints. |
| H AI Agent | Retain advisory regression tests. Execute acceptance requires policy approval first, then role/tool denials, independent approval, revalidation, idempotency, audit, cost limits, retry controls and human hiring ownership. |
| I Executive Dashboard | Check role-appropriate widgets, filter/drill-down and saved preferences across Arabic/English layouts and scoped PDF/Excel outputs. Validate AI briefing against actual authorized facts. |
| J Notification & Approval | Check inbox visibility, reminders and escalations for eligible users. Actions honor the original approvals and cannot be replayed or self-approved. |
| K Organization Settings | Check scoped changes and audit, unauthorized config denial, historical branding preservation, and mandatory permission and safety guards. |

Run final cross-domain simulation on an isolated dataset under the [commercial readiness roadmap](DISTRIBUMIND_COMMERCIAL_READINESS_ROADMAP.md). Capture workflow and exception acceptance, then pass the separate production, pilot and launch reviews. The owner-provided legal and security research gate precedes relevant implementation or release.
