# DistribuMind Required Decisions

This file records unresolved domain choices found in the official project brief, decision-intelligence specification, and approval register. Implementations must not turn the suggested options below into approved business rules.

## Needed from the product owner / supervisor

1. **Credit exposure approved:** Count unpaid invoice balances plus confirmed commitments that have yet to be invoiced. Exclude draft orders and avoid double counting. Managers may approve an exception with a reason and an audit event.
2. **Costing approved for the MVP:** Use the V12 weighted-average warehouse cost captured at stock issue for fulfilment and profitability. Pricing or profitability views must disclose unknown cost when a historical balance has no reliable cost.
3. **Demo billing approved:** Use EGP and create invoices from posted fulfilments. Tax and e-invoicing are outside this demo scope. BR-06 supplies two-decimal HALF_UP rounding. Any production numbering or regulatory rules still require review.
4. **Price overrides:** BR-22 defines customer-specific before general pricing and the highest qualifying quantity tier within a list. The owner approved rejecting ambiguous overlapping prices at the same priority. BR-25 requires audited Manager approval for overrides. The approval request lifecycle and the configuration of `max_discount_pct` still need confirmation.
5. **Sales discounts and invoice rounding approved:** Use a fixed EGP discount per sales-order line, enforce the configured percentage cap, and require a manager’s reason beyond it. For partial fulfilment, allocate the original discount proportionally by quantity and apply the rounding remainder to the final invoice. Any additional order charges or non-list price overrides still require their own approved workflow.
6. **Payment handling approved:** Record explicitly allocated partial payments against the same customer’s open invoices and reject overpayment. BR-38 permits voiding only when nothing has been paid. BR-39 defines outstanding as invoice total less allocations and approved credit notes.
7. **Returns approved for the MVP:** Use posted, invoiced quantities up to the unreturned amount. Warehouse inspects items, Finance approves, and accepted items receive a credit note at the original net invoice price.
8. **Delivery approved for the MVP:** Assign an existing DELIVERY-role user and sequence stops manually. Use total fulfilled product weight in kilograms against vehicle capacity. Missing weights or kilogram capacity block dispatch. The existing manager override setting is disabled by default.
9. **Scenario scope approved:** Use versioned calculations from posted data or a relevant current ERP snapshot and explicit user assumptions for all six scenario types. Unsupported estimates such as service time, stockout probability, overdue risk and on-time probability remain unavailable. AI can explain only persisted calculated results and assumptions.
10. **Profile image formats and retention:** The implementation now validates and stores decodable JPEG/PNG bytes. Confirm if WebP is required and define retention/cleanup policy for replaced images before adding conversion or deletion behavior.
11. **Authentication and role administration:** JWT access/refresh is directed by the current implementation request and supersedes the older TBD note. Roles remain the seven fixed RBAC roles; confirm whether administrators need custom role creation/permission editing or only assignment of these fixed roles.
12. **Single-company scope and deployment:** Confirm single legal entity vs multi-entity, hosting target, and whether the demo must be launchable through a single Compose stack.

## Independent work allowed while decisions are pending

- **Delivery coordinator approved for Phase 2.1.** The new role is assigned explicitly by an administrator. Existing drivers retain only assigned plan and stop access. Existing coordinators need an intentional role assignment before using planning and fleet actions.
- **Operational edges pending.** The ledger correction requirement supports audited, reasoned stock adjustments. A receipt-specific reversal that changes PO quantities and weighted-average history needs an approved correction policy. Separate pick/pack inventory states and replan rules for failed stops also lack a complete approved transition model. The existing issue and failed-stop workflows remain available.

Read-only reporting, typed API validation, auth/session integration, fixed-role assignment, catalog and procurement screens, movement-proxy demand planning, operational dashboard counts, accessibility improvements, safe file signature/content validation, and documentation of unavailable metrics can proceed without resolving financial policy.
