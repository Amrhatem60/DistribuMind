# Phase 2.1 remediation plan

Phase 2 acceptance starts from the recovery audit's 18.25 of 22 criteria. Preserve the working tree and existing PostgreSQL database. Use forward migrations and disposable verification databases.

| Milestone | Audit findings and remediation | Acceptance evidence |
| --- | --- | --- |
| A | Stale dashboard and summary results, duplicate chat retries, deletable rate counters, provider call inside DB transaction | Change reports with delayed responses, fail and recover requests, retry the same saved message, check quota after deletion and concurrent sends, prove the provider runs outside a transaction |
| B | Driver/coordinator scope, role parity, public registration abuse, session and provider configuration, V23 upgrade | Independent role fixtures, negative record tests, persisted upgrade comparisons, document session and private provider assumptions |
| C | Module operation coverage and existing gaps in receipt reversal, fulfilment, finance, dispatch and returns | Drive actual operations and failures through the final system; identify policy-dependent work separately |
| D | Reporting coverage and stable grouping, larger lists and payloads, inconsistent validation and UI states, assistant provenance and motion | Verify source totals and edge cases, payload ceilings, rendered responsive states and accessibility controls |
| E | Temporary browser scripts, stale contracts, inherited test records and remaining decisions | Repository-owned smoke harness, independent reports, clean CMD procedure and acceptance scoring |

Externally limited items include source design fidelity, live Claude, verified geography and deployment decisions. Phase 3 remains outside scope.
