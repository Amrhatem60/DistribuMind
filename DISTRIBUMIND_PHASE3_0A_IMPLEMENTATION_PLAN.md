# Phase 3.0-A implementation plan

The application paths in local HEAD 59c1201 match adc9b10 and merge 450115a. HEAD adds seven Phase 3 planning documents. Preserve the pre-existing untracked planning file. Source and contracts were traced using the Phase 3 audit evidence index, Phase 2.1 handover and matrix, the API/RBAC/schema extracts, original PDF architecture and ERD pages, schema delta, V1–V28, and current Spring sources.

- A0 establishes the baseline, endpoint matrix and isolated PostgreSQL. Use a newly initialized loopback cluster with a unique data directory and a disposable role. Verify database identity and data directory before fixture writes. Restrict AI verification to mock mode. Phase 2.1 evidence is historical.
- A1 adds V29 warehouse activation and assignment history. Retain catalog active status separately from operational activation. Assign a current warehouse-role account as primary and activate explicitly. Serialize assignment changes against warehouse operations and protect primary-manager eligibility in identity administration.
- A2 applies relationship predicates before pagination and aggregation and enforces command checks using persisted ownership. Keep explicitly authorized oversight, customer assignment and driver stop access. Apply scope to dependent resources including notifications and exports where present.
- A3 adds independent approvals. Bind approval and operation to current request provenance, locked scope and payload. Apply changes to the existing submission/approve path where it provides a sufficient boundary. Hold unsupported overrides. Preserve stock and credit formulas.
- A4 connects the existing UI, analytics and assistant authorization paths. Verify current warehouse grants at AI context construction, finalization and replay. Use dedicated scope rules for global oversight and linked sales/finance access.
- A5 verifies fresh/populated upgrades, two-site authenticated API behavior, races, existing workflows and representative browser behavior.
- A6 reconciles the API, RBAC, schema, test matrix and handover with actual results.

No assignments are inferred. Before rollout, use a production-owner-reviewed inventory of in-flight receipts, transfers, reserved orders, return inspections and delivery plans. Activate each warehouse after choosing and recording a verified primary manager and the necessary staff. No temporary operational exception is approved.


### Final remediation authorization

The owner authorized a scoped BR-LOG-002 capacity gate, reciprocal transfer verification, lock-order reconciliation and read-only legacy diagnostics. The final remediation evidence is in the test matrix and closure report. Phase 3.0-B stays pending owner approval.
