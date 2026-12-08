# Phase 2.1 progress

## Baseline and continuation

Reviewed the Phase 2 brief, recovery audit, AGENTS.md, prior progress, working tree and retained verification. The Phase 2 changes are present and uncommitted. The prior database evidence is historical. All new verification uses disposable resources.

### Milestones A and B

- The report subtree is keyed by period and refresh revision. Overview, charts and summary cancel independently. Node suite passed five tests, including two report lifecycle regressions.
- V25 adds assistant request leases and independent per-account usage events. Retry references a saved message, duplicate requests are replayed, stale claims can be retried, and provider work runs outside the claim and finalization transactions. The first focused run passed seven PostgreSQL tests.
- The owner selected a dedicated Delivery Coordinator role. V26 creates the role and driver lookup index without granting permissions to existing users. Delivery plan list and detail now scope drivers, and the list fetches stops in a batch. The coordinator holds planning and vehicle permissions. Assigned drivers retain stop outcomes. V27 adds public-registration abuse control.
- The first integrated backend package ran 35 tests with zero failures/errors/skips, including a sanitized populated V23-to-V24 and forward migration rehearsal. It compared original rows and identifiers, balances, allocations, delivery stops, and scenario records. This run predates further analytics and provenance changes.

### Milestones C through E

- Added receipt and transfer audit events, recent invoice allocations, reporting breakdowns, role-scoped paged delivery access, debounced shared searches, registration validation, response provenance and shared success feedback.
- The repository-owned suite verified nine distinct accounts, refresh rotation and deactivation, procurement and stock transfers, partial payment, delivery failure/completion, six What-If models, standalone AI failure/recovery, and Chrome state changes. A further order-to-cash and returns pass initially stopped at the HTTP confirmation contract because the test omitted the required JSON body. The harness now supplies it.
- Latest backend release package recorded 36 passing tests with no skips, including quota concurrency and upgrade comparison. Frontend lint, six Node tests and the production bundle passed. FastAPI recorded 40 passing tests with two upstream deprecation warnings. No paid request ran.
- The final clean run passed all six groups. It verified customer-specific price precedence, overlap rejection, Sales Rep confirmation, Warehouse partial issue and replay, Finance invoice issuance, approved return credit and one-time restock. Chrome again verified the production bundle at desktop, tablet and mobile widths, the dashboard’s late/error/empty transitions, the assistant retry after provider recovery, and the delivery schematic.
- Verification is recorded in the [test matrix](DISTRIBUMIND_PHASE2_1_TEST_MATRIX.md). The remaining acceptance and policy limits, changes and startup commands are in the [handover](DISTRIBUMIND_PHASE2_1_HANDOVER.md). The next action is owner review of that handover and any Phase 3 authorization.

### Recovery confirmation

- On 2026-12-08, reconciled the working tree against the retained release Maven/Surefire output, frontend artifact and final disposable Spring/Chrome run. The release suite contains eight assistant PostgreSQL tests, including the added concurrent quota test. No newer backend, frontend or browser harness sources were found and the browser script passed `node --check`. The full suites were carried forward from the verified build.
- The disposable services were stopped at the end of verification. The existing PostgreSQL project container was still healthy at that check. No application code, migration or project record was changed during the handover recovery.
