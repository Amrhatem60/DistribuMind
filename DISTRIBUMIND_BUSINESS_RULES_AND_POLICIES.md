# DistribuMind — Business Rules & Policies

**Version:** 1.0 | **Date:** 2026-12-08 | **Status:** Owner-approved direction; research-backed audit baseline, not implementation authorization.

## 1. Purpose and evidence discipline

Target: small and medium B2B wholesale/distribution businesses, initially an Egyptian university-project demonstration. This document defines operational correctness and decision support, not a claim of statutory accounting compliance or validated product-market fit. English is used for repository and Codex compatibility. P0 = essential correctness; P1 = valuable optimization; P2 = optional expansion. F = foundation/Phase 2.1 closure candidate; E = Phase 3 expansion. Every rule is a DistribuMind policy unless explicitly described as an external standard. Vendor documentation demonstrates established practice, not a universal requirement or proof of local demand. Validate commercial assumptions with actual distributors before production.

### Baseline evidence

The supplied Phase 2.1 handover, progress and test matrix report 19.50/22 acceptance, 36 Maven, 40 Python and 6 Node tests, six API/browser groups and disposable V1–V28 migration verification. They report partial fulfilment, two-stage transfers, credit overrides, payment allocation, returns and coordinator/driver isolation. Receipt-specific reversal costing, distinct pick/pack, failed-route replanning and fleet history remain open. Warehouse record scope requires further verification. Live Claude, production and exhaustive UAT remain open. These are reported results, not an independent code audit.

## 2. Research register

Accessed 2026-12-08. Source identifiers below support the design rationale; exact workflow choices and thresholds are local policies.

| ID | Source and link | Application |
|---|---|---|
| S01 | [IFRS Foundation — IAS 2 Inventories](https://www.ifrs.org/issued-standards/list-of-standards/ias-2-inventories/) | Permitted cost formulas, valuation and expense recognition |
| S02 | [Odoo — Average price on returned goods](https://www.odoo.com/documentation/18.0/applications/finance/accounting/get_started/avg_price_valuation.html) | Moving-average example and distinction between returns and corrections |
| S03 | [Microsoft — Warehouse management overview](https://learn.microsoft.com/en-us/dynamics365/supply-chain/warehousing/warehouse-management-overview) | Work sequencing, picking exceptions, shipment preparation |
| S04 | [Microsoft — Wave creation and processing](https://learn.microsoft.com/en-us/dynamics365/supply-chain/warehousing/wave-processing) | Reservation before warehouse release |
| S05 | [Oracle — Promising and sourcing rules](https://docs.oracle.com/en/cloud/saas/supply-chain-and-manufacturing/26d/faiom/set-up-promising-rules-and-sourcing-rules-for-order-management.html) | ATP and alternative supply sources |
| S06 | [Microsoft — Partial transfer release](https://learn.microsoft.com/en-us/dynamics365/supply-chain/warehousing/batch-release-of-partially-reserved-transfer-orders) | Partial transfer fulfilment |
| S07 | [Odoo — Reordering rules](https://www.odoo.com/documentation/18.0/applications/inventory_and_mrp/inventory/warehouses_storage/replenishment/reordering_rules.html) | Forecast-based min/max replenishment |
| S08 | [Microsoft — Credit and collections](https://learn.microsoft.com/en-us/dynamics365/finance/accounts-receivable/cm-credit-and-collections-overview) | Credit holds, limits and aging |
| S09 | [Microsoft — Cash flow forecasting](https://learn.microsoft.com/en-us/dynamics365/finance/cash-bank-management/cash-flow-forecasting) | Liquidity accounts and transaction-based cash projections |
| S10 | [OpenStax — Time value of money](https://openstax.org/books/principles-finance/pages/7-summary) | PV/FV and discounting |
| S11 | [Google OR-Tools — Vehicle routing](https://developers.google.com/optimization/routing/vrp) | Distance matrices, capacity and time windows |
| S12 | [Forecasting: Principles and Practice — Time series cross-validation](https://otexts.com/fpptr/tscv.html) | Chronological evaluation |
| S13 | [OWASP — Authorization Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html) | Least privilege, object-level checks, deny by default |
| S14 | [NIST — AI RMF Core](https://airc.nist.gov/airmf-resources/airmf/5-sec-core/) | AI risk governance and monitoring |
| S15 | [Odoo — Landed costs](https://www.odoo.com/documentation/19.0/applications/inventory_and_mrp/inventory/inventory_valuation/landed_costs.html) | Additional acquisition costs |

## 3. Rule catalogue

Each row specifies enforceable behavior, accountable actor, consequences and a minimum acceptance test. References indicate supporting rationale, not that the source mandates the exact rule. All writes require authorization, validation, atomicity where applicable and audit evidence. No AI or UI-only enforcement.

### Organization and warehouse authority

| ID / priority | Rule and exception | Actor / effect | Acceptance test / basis |
|---|---|---|---|
| BR-WH-001 P0 F | Each operational warehouse has one explicitly assigned primary manager; one manager may cover several warehouses. Legacy unassigned warehouses remain readable to authorized oversight but new scoped operations require assignment. | Admin assigns; Manager oversees; no stock effect. | Unassigned warehouse cannot release new work; existing records preserved. S13, local policy. |
| BR-WH-002 P0 F | Staff may operate only in explicitly assigned warehouses; global oversight does not automatically confer posting authority. | Backend checks action and record for lists, details, writes, reports and AI. | Peer warehouse access denied even by direct ID. S13. |
| BR-WH-003 P0 F | Route released tasks to the responsible warehouse queue; manager assigns eligible staff; retain assignment history. | Warehouse manager; no posting on assignment. | Cairo task cannot be assigned to Giza-only worker. S03, local policy. |
| BR-WH-004 P1 E | Temporary delegation has start/end, scope and revocation; no privilege expansion. | Admin/authorized manager; audit. | Expired delegation denied. S13, local policy. |
| BR-SEC-001 P0 F | Preserve existing roles and explicit coordinator/driver split; no automatic privilege elevation during migration. Deny by default. | Admin; authorization only. | Legacy accounts gain no new permissions. S13, handover. |
| BR-SEC-002 P0 F | Sensitive approvals cannot be self-approved; small-company exception requires a separate authorized approver or documented escalation, not silent bypass. | Manager/Finance; approval audit. | Requester cannot approve own high-risk correction. Local control policy. |

### Master data, inventory and costing

| ID / priority | Rule and exception | Actor / effect | Acceptance test / basis |
|---|---|---|---|
| BR-MD-001 P0 F | Unique stable SKU; explicit base UOM and validated positive conversions; preserve historical conversion snapshots. | Catalog administrator; quantity normalization. | 2 cartons × 24 pieces = 48 pieces; reject incompatible units. Local policy. |
| BR-MD-002 P0 F | Deactivate referenced master records rather than deleting history; reject new transactions with inactive records. | Authorized master-data owner. | Historical invoice still readable after product deactivation. Local policy. |
| BR-INV-001 P0 F | Sellable on-hand excludes quarantined, damaged and expired stock; available = sellable on-hand minus active reservations. No negative available stock. | Warehouse/fulfilment; reservation affects availability, not physical stock. | Two concurrent requests for 80 from 100 cannot both reserve 80. S04, S05. |
| BR-INV-002 P0 F | Posted movements immutable; corrections use linked compensating entries, unique operation IDs and reasons. | Authorized warehouse/finance; quantity and value reconciliation. | Replay creates no second movement; original remains visible. Local control policy, S01. |
| BR-INV-003 P0 F | Adopt perpetual moving weighted average for interchangeable goods only after verifying existing valuation scope and migration compatibility. Do not mix cost formulas silently. | Finance approves cost pool; receipts update average; issues capture cost. | 100×10 + 100×14 gives average 12. S01, S02. |
| BR-INV-004 P0 F | Receipt error correction is distinct from actual supplier return. Simple correction allowed only when dependent movements and financial postings are absent or safely reconciled. Otherwise hold for Finance-approved adjustment; no historical COGS overwrite. | Warehouse requests; manager verifies; Finance approves valuation. | Erroneous 20 units at 14 removed from 200 units valued 2400 yields 180 units valued 2120, average 11.777… only in simple case. Subsequent sale blocks simple reversal. S01, S02, local control. |
| BR-INV-005 P0 F | Transfer reserves at source, dispatches to in-transit custody, receives at destination after verification. Shortage/damage remains exception until resolved. | Source and destination managers; preserve carrying cost; no revenue. | Dispatch 40, receive 38: 2 remain unresolved, not duplicated. S06. |
| BR-INV-006 P0 F | Stock count records observed quantity, variance, reason and approval; adjustment is a separate posting. | Staff counts, manager approves; Finance reviews material value. | Count does not change balance before posting. Local control. |
| BR-INV-007 P1 E | Batch/expiry required for configured products; FEFO physical picking for expiring goods, FIFO physical rotation otherwise when applicable. Accounting valuation remains separate. | Warehouse; quarantine expired lots. | Earlier eligible expiry selected; expired lot blocked. Local policy; additional traceability research required before implementation. |
| BR-INV-008 P1 E | Acquisition costs and write-downs must be separately documented; missing cost is unknown, not zero. | Finance; valuation adjustments, not arbitrary edits. | Missing landed cost flagged; no fabricated margin. S01, S15. |

### Procurement and replenishment

| ID / priority | Rule and exception | Actor / effect | Acceptance test / basis |
|---|---|---|---|
| BR-PO-001 P0 F | Draft → submitted → approved → partially received/received → closed; cancellation only for unfulfilled remainder under policy. | Purchasing requests, Manager approves; receipt drives inventory. | Unapproved PO cannot post receipt. Local policy, existing baseline. |
| BR-PO-002 P0 F | Accepted and rejected quantities separate; only accepted stock becomes sellable. Overreceipt disabled by default; approved tolerance configurable. | Warehouse verifies; purchasing resolves supplier discrepancies. | Receive 80 accepted + 20 rejected against 100; sellable increases 80 only. Local policy. |
| BR-PO-003 P0 F | Receipt correction updates net accepted PO quantity and open remainder; closed PO requires explicit reopening or exception; reconcile any supplier bill if supported. | Purchasing/Finance; no automatic debt rewrite. | Correct 20 of 100; PO reflects 80 net accepted or documented closure exception. S01, local policy. |
| BR-PO-004 P1 E | Reorder recommendations use inventory position, lead time, demand, safety stock, open supply and commitments without double counting. | Purchasing approves draft; no automatic binding order. | 50/day × 7 + 100 = ROP 450; confirmed inbound counted once. S07, local formula. |
| BR-PO-005 P1 E | Supplier scorecard measures actual lead time, on-time receipts, accepted rate and cost; show sample size and missing data. | Purchasing/Manager; recommendation only. | Supplier without receipts has unknown score. Local policy. |
| BR-PO-006 P2 E | EOQ = sqrt(2DS/H) only with positive annual demand D, order cost S and annual holding cost H; disclose steady-demand assumptions; respect pack multiples and capacity. | Purchasing; advisory. | Missing H prevents EOQ; no invented cost. Local analytical policy; validate method before build. |

### Sales, allocation and fulfilment

| ID / priority | Rule and exception | Actor / effect | Acceptance test / basis |
|---|---|---|---|
| BR-SO-001 P0 F | Confirmation validates customer, price, credit and supply policy; order, fulfilment, delivery and invoice states remain independent. | Sales Rep/Manager; commitment, not automatic revenue. | Confirmed order does not imply delivered or paid. S05, local policy. |
| BR-ALLOC-001 P0 E | Compare eligible single warehouse, split, transfer and dated inbound options; exclude infeasible sources before ranking. Prefer complete on-time fulfilment then lowest verified total cost; configurable priorities and stable tie-break. | Allocation service proposes; authorized manager overrides with reason. | Nearest warehouse insufficient; feasible alternate offered. S05. |
| BR-ALLOC-002 P0 E | Separate immediate available stock from dated ATP; inbound never becomes physical stock before receipt. Missing travel/cost data means unknown ranking or manual decision. | Sales/warehouse; no double promise. | Same inbound supply cannot satisfy two promises beyond quantity. S05. |
| BR-ALLOC-003 P0 E | Split, backorder, substitution or revised delivery date requires applicable customer agreement; substitutions never silent. Revalidate availability before atomic reservation. | Sales/Manager; commitments only. | Concurrent stale recommendation fails safely. S05, local policy. |
| BR-FUL-001 P0 F | Per fulfilment line: reserved → picking → picked → packing → ready → dispatched; partial quantities and exceptions tracked independently. | Staff executes; warehouse manager supervises. | Pick/pack does not reduce physical on-hand. S03, S04. |
| BR-FUL-002 P0 F | Short pick records actual quantity, reason and review; release/reallocate only affected reservation; stock variance requires separate count. | Staff/manager; no invented stock. | Pick 450 of 500; remaining 50 unresolved or reallocated, never delivered. S03. |
| BR-FUL-003 P0 F | Dispatch consumes reservation and posts stock issue exactly once, tracking custody; cancellation before dispatch releases reservation; after dispatch use return/recovery. | Warehouse; stock and captured cost. | Repeated dispatch cannot deduct twice; cancel restores availability only before dispatch. S03, local policy. |
| BR-FUL-004 P0 F | Invoice eligibility and COGS recognition follow approved control-transfer and billing policy; do not assume dispatch always equals revenue recognition. | Finance; reconcile goods in transit and posted costs. | Failed delivery does not silently recognize revenue or reverse debt. S01; accounting review required. |

### Pricing, credit, collections and financial intelligence

| ID / priority | Rule and exception | Actor / effect | Acceptance test / basis |
|---|---|---|---|
| BR-PRICE-001 P0 F | Preserve verified customer-specific precedence and tier selection; snapshot price, discount, currency and tax basis at confirmation; changes require authorized revision. | Sales/Manager; contractual price. | Later price-list change leaves existing invoice unchanged. Local policy, baseline. |
| BR-PRICE-002 P1 E | Discount and minimum-margin thresholds configurable; override requires reason and appropriate approval; unknown cost blocks automatic margin approval. | Manager/Finance. | Below-margin order held, not silently accepted. Local policy. |
| BR-CR-001 P0 F | Exposure = outstanding posted receivables + remaining uninvoiced committed credit sales, net of valid credits without double counting. Recheck atomically at confirmation and material changes. | Finance/Manager; credit hold. | Invoicing a committed order moves exposure category, not doubles it. S08. |
| BR-CR-002 P0 F | Credit override limited by amount, order/customer, expiry and approver; record reason; no unlimited default. | Authorized Finance/Manager, not requesting Sales Rep. | Expired override rejected. S08, local policy. |
| BR-FIN-001 P0 F | Posted invoice/payment/credit immutable; use linked corrections; allocation cannot exceed available payment or outstanding balance; unallocated money remains explicit. | Finance; AR reconciliation. | Payment 600 against 1000 leaves 400; replay no duplicate allocation. Local policy, baseline. |
| BR-FIN-002 P1 E | Aging uses outstanding balance and contractual due date as of reporting date; configurable buckets, default current/1–30/31–60/61–90/90+ days. | Finance; collection queue. | Due today is current; historical report uses as-of allocations. S08, local buckets. |
| BR-FIN-003 P0 E | PV = FV/(1+r)^t; FV = PV(1+r)^t; NPV = sum of signed discounted cash flows. Use dated cash flows, annual effective rate and documented ACT/365F default; rate > -1. | Finance configures rate; analysis only. | 100000 due in exactly half a year at 25% gives 89442.72; invoice remains 100000. S10. |
| BR-FIN-004 P0 E | Separate nominal and real analysis; real rate = (1+nominal)/(1+inflation)-1. Do not discount nominal flows using real rates or double-count financing risk. | Finance; sensitivity only. | Equivalent consistent nominal/real scenarios reconcile. S10, local method. |
| BR-FIN-005 P1 E | Compare early-payment discount against delayed cash PV and risk using identical cost assumptions; no automatic contract changes or interest charges. | Finance approves offer. | Compare 98000 now with 100000 later at configured rate. S10. |
| BR-FIN-006 P1 E | Cash projection = opening verified liquidity + dated expected inflows − outflows; separate committed and estimated flows; missing AP/expenses/opening cash makes projection incomplete. | Finance; no fabricated balances. | Missing opening cash yields net-flow projection only. S09. |
| BR-FIN-007 P1 E | Profitability separates net revenue, captured COGS, direct delivery/handling and allocated overhead; disclose allocation basis and missing costs. Economic contribution is not accounting profit. | Finance/Manager. | 100000 revenue − 75000 COGS − 1500 direct delivery = 23500 contribution before other costs. S01, local policy. |
| BR-FIN-008 P1 E | Explainable credit risk uses business payment history, overdue exposure and approved thresholds; no invented probability of default or sensitive personal attributes. | Finance reviews; advisory. | No history → insufficient data, not low risk. S08, local policy. |
| BR-FIN-009 P2 E | DSO/DIO/DPO and cash conversion cycle only when matching period balances and denominators exist; CCC = DSO + DIO − DPO. Break-even only with valid fixed/variable cost assumptions. | Finance; analytical. | Missing AP makes DPO and CCC unavailable. Local analytical policy; further method validation. |

### Returns, logistics and fleet

| ID / priority | Rule and exception | Actor / effect | Acceptance test / basis |
|---|---|---|---|
| BR-RET-001 P0 F | Return linked to original sale/line; cumulative return cannot exceed eligible quantity; inspect disposition before restock. | Warehouse inspects; Finance approves credit. | Damaged return quarantined; duplicate receive rejected. Local policy, baseline. |
| BR-RET-002 P0 F | Credit uses original eligible net selling price and applicable tax treatment; restock valuation uses approved captured-cost policy; refund and credit are distinct. | Finance; AR and inventory reconciliation. | Current price changes do not inflate original-sale credit. S01, local policy. |
| BR-LOG-001 P0 F | Vehicle and driver bookings cannot overlap; maintenance/unavailable intervals block assignment; revalidate concurrently. | Coordinator; schedule history. | Two simultaneous overlapping bookings: one rejected. S11, local policy. |
| BR-LOG-002 P0 F | Validate both weight and volume against vehicle capacity with explicit units; missing measurements require resolution or documented manual verification, never assumed zero. | Coordinator/warehouse; dispatch gate. | 3100 kg on 3000 kg vehicle blocked. S11. |
| BR-LOG-003 P0 F | Each delivery attempt records outcome, reason, timestamp and assigned driver; coordinator decides retry, reschedule or return. Preserve prior attempts. | Driver reports; coordinator replans. | Failed stop creates new attempt without overwriting history. Local policy, S11 rationale. |
| BR-LOG-004 P0 F | Failed delivery remains in dispatched custody until verified handover or warehouse receipt; inspect returned goods before sellable restock. No automatic invoice cancellation. | Driver/warehouse/Finance. | Failed stop alone does not increase warehouse stock. Local control policy. |
| BR-LOG-005 P1 E | Route optimization uses verified distance/time matrix, capacity, service windows and configured objective; report infeasible/unassigned stops and solver limits. | Coordinator approves route. | Missing matrix yields schematic/manual plan, not invented ETA. S11. |
| BR-LOG-006 P1 E | Record vehicle status intervals, trip cost and actual delivery times; utilization uses defined available capacity/time denominator; failed attempts included in cost-to-serve. | Coordinator/Finance. | Missing history yields unavailable utilization. S11, local policy. |

### Forecasting, reporting and AI

| ID / priority | Rule and exception | Actor / effect | Acceptance test / basis |
|---|---|---|---|
| BR-PLAN-001 P1 E | Distinguish observed sales, requested demand, returns and stockout periods; missing observations are not zero. | Planning/Manager; forecast inputs. | Stockout week flagged as censored, not normal zero demand. Local policy, S12 rationale. |
| BR-PLAN-002 P1 E | Compare naive baseline, moving average and exponential smoothing using chronological backtests; choose by relevant horizon and error; report MAE, WAPE where denominator positive, bias and sample size. | Planning; no operational mutation. | No future data in training; zero actual denominator gives unavailable WAPE. S12. |
| BR-PLAN-003 P1 E | Insufficient history produces explicit fallback/manual plan; ABC thresholds, dead-stock windows and safety stock are configurable. | Manager approves; recommendation only. | New SKU has no fabricated accuracy. Local policy. |
| BR-KPI-001 P0 F | Define metric source, event date, scope, denominator and missing-data behavior; distinguish zero from unknown; preserve dashboard period consistency. | Manager/Finance; read only. | Empty period never displays prior-period totals. Handover, local policy. |
| BR-KPI-002 P1 E | Revenue from eligible posted net sales, gross profit = net revenue − captured COGS; on-time rate uses completed deliveries with known promised/actual dates; report missing dates and failed stops separately. | Finance/Manager. | Zero denominator returns unavailable; unlike units not summed. S01, local KPI policy. |
| BR-AI-001 P0 F | AI receives only authorized, bounded context; deterministic backend results authoritative; model explains rather than invents or posts transactions. | Manager/authorized users; read-only. | Cross-warehouse unauthorized context never sent. S13, S14. |
| BR-AI-002 P0 F | Preserve request idempotency, durable quota, conversation ownership, short DB transactions and provenance labels. | System; no duplicate writes. | Retry yields one question/reply; deletion cannot reset quota. Handover, S14. |
| BR-AI-003 P1 E | Recommendations show inputs, date, assumptions, alternatives, missing data and approval requirement; scenario runs never mutate operational records. | Manager reviews. | Mock/live clearly distinguished; unavailable provider leaves ERP usable. S14. |

## 4. Policy decisions and dependencies

| Decision | Approved direction | Before implementation |
|---|---|---|
| D01 | Moving weighted average for interchangeable stock | Audit current cost pool (company vs warehouse), historical COGS, precision, transfer and zero-stock handling. Finance must approve complex correction treatment. |
| D02 | Separate picking/packing and dispatch | Map existing fulfilment transitions and reservation semantics; migrate without duplicate issues. |
| D03 | Failed delivery attempts and custody | Establish goods-in-transit and control-transfer/billing policy; reconcile returns and partial delivery. |
| D04 | Fleet scheduling | Define timezone, booking intervals, maintenance, weight/volume units and legacy missing measurements. |
| D05 | Warehouse manager/staff assignments | Map existing WAREHOUSE/MANAGER roles; explicit assignments only; no automatic elevation or data deletion. |
| D06 | Financial assumptions | EGP demo default, currency precision and rounding approved by Finance; discount rate, credit thresholds, tax, payment terms and inflation must be configured, not guessed. |
| D07 | Routing and AI | No paid calls without approval; schematic and mock remain clearly labeled; provider selection deferred. |
| D08 | Production | Session storage, proxy policy, retention, backups, legal/tax requirements and accessibility acceptance remain separate release gates. |

## 5. End-to-end acceptance gates

| Gate | Scenario and expected outcome |
|---|---|
| A01 | Two warehouses, separate managers and staff: list/detail/write/report/AI access scoped; no implicit elevation. |
| A02 | 100 units, two simultaneous 80-unit orders: total reserved <=100; retry and cancellation reconcile. |
| A03 | Nearest warehouse 200, alternate 800, order 500: compare single/split/transfer with real or explicitly configured inputs; no invented cost. |
| A04 | Receipt correction example above; repeat correction rejected; later sale triggers controlled Finance review; PO and ledger reconcile. |
| A05 | Partial pick 450/500, pack and dispatch 450: only dispatched quantity issued, remainder tracked. |
| A06 | Transfer 40, receive 38: source, transit and destination quantities reconcile; discrepancy recorded. |
| A07 | Invoice 1000, payment 600, approved credit 100: outstanding 300; duplicate allocation blocked. |
| A08 | Credit exposure before/after invoice issuance does not double count; simultaneous confirmations respect limit. |
| A09 | Failed delivery followed by retry or return: custody and attempts retained; no premature restock or invoice reversal. |
| A10 | Overlapping vehicle/driver bookings and overload rejected under concurrency. |
| A11 | PV and NPV fixtures reconcile to independent calculations; no change to posted invoice or ledger. |
| A12 | Cash projection with missing opening balance/AP labeled incomplete; forecast backtest avoids leakage. |
| A13 | AI outage, retry, ownership, quota and mock provenance regressions pass; no unauthorized business mutations. |
| A14 | Populated migration rehearsal preserves identifiers, balances, historical costs, assignments and records; forward-only migration. |

## 6. Audit and implementation sequence

1. Save and review the existing Phase 2.1 baseline; back up the intended database before applying pending migrations. Use disposable data for acceptance writes.
2. Codex performs read-only full-project audit against this catalogue and original PRD/SRS. For each ID record source paths, entities, API/UI, tests, status (verified/partial/missing/conflict/blocked), and evidence. Do not treat this document as proof of implementation.
3. Resolve policy conflicts and data gaps; approve exact accounting treatment and migration plan. If evidence is insufficient, document the blocker rather than guessing.
4. Foundation milestone: warehouse authorization, inventory/reservation integrity, receipt corrections, pick/pack, custody and scheduling. Sequence by dependency, not by UI page.
5. Expansion milestones: multi-warehouse allocation, financial intelligence, replenishment, logistics, forecasting and grounded AI. Preserve existing modular monolith and independent FastAPI unless audit proves a need to change.
6. Verify each milestone with unit, PostgreSQL concurrency, authorization, migration, API and representative browser tests. No destructive operations, paid API calls, commits or pushes without authorization.

## 7. Limits and change control

This is desk research using standards, vendor documentation and educational references, not interviews or Egyptian market survey data. No Egyptian tax/e-invoicing, statutory accounting, privacy or retention compliance claim is made. FEFO/traceability, EOQ, detailed accounting recognition, local regulatory rules and exact financial KPI conventions require targeted source verification before their implementation. The source register supports principles; local thresholds, approval routing, formulas' implementation conventions and feature priorities are design decisions, not externally mandated defaults. Update each rule with version, owner, rationale, source, effective date and regression tests whenever changed. Do not silently override original project requirements: record conflicts for owner review. No application code or database has been modified by this document.
