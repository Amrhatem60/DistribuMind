# Phase 3.0-C owner-approved decisions

Approved 2026-12-12. These are academic-release policies. The cited standards and vendor examples supply context. Detailed trade-offs remain in `artifacts/phase30c-preimplementation/IMPLEMENTATION-PLAN.md`.

| ID | Approved behavior |
|---|---|
| C-D1 | Durable reservation before commitment. Partial order shipments carry their own packed quantities, atomic, capacity-checked stock issue and cost capture, and assigned-driver delivery proof. Billing uses eligible delivered quantities and original terms. Historic ambiguity and failed custody remain held. |
| C-D2 | CASH requires verified, earmarked available funds. Unfunded commitment uses ordinary credit controls. Serialize at customer level, distinguish eligible receivables and unsecured commitments, and bind one independent Finance exception to exact material revision and ceiling with at most 24 hours before commitment. EGP amounts use HALF_UP at two decimals; inventory retains B precision. |
| C-D3 | Record payment independently from allocation. Keep explicit unapplied cash and remaining customer credit, authorize later settlement and preserve immutable originals through approved linked corrections. Separate refund authority. |
| C-D4 | Physical receipt and inspection before credit. Independent Finance approval and live receipt-site checks. Sellable returns use original captured cost; unknown cost stays held and damaged custody stays outside sellable inventory. |

Transfer of control and inventory expense context are documented by [IFRS 15](https://www.ifrs.org/issued-standards/list-of-standards/ifrs-15-revenue-from-contracts-with-customers/) and [IAS 2](https://www.ifrs.org/issued-standards/list-of-standards/ias-2-inventories/). [Microsoft's customer payment workflow](https://learn.microsoft.com/en-us/dynamics365/finance/cash-bank-management/tasks/customer-payment-overview) and [sales returns workflow](https://learn.microsoft.com/en-us/dynamics365/supply-chain/sales-marketing/sales-returns) illustrate later settlement and distinct physical and financial outcomes. No statutory accounting scope was approved.
