# Phase 2.1 acceptance test matrix

The automated suites below use disposable data. Browser-side tests run against the production frontend bundle. The browser harness also uses authenticated real HTTP calls for workflows that it does not drive through the UI. The earlier Phase 2 report preserves historical verification and is distinct from this matrix.

## Automated and integration checks

| Check | Final result | Evidence |
| --- | --- | --- |
| Spring Maven compilation, package, tests | 36 passed, 0 failures, 0 errors, 0 skipped | JUnit/Surefire, PostgreSQL Testcontainers |
| Fresh schema and Hibernate | Passed | V1–V28 on disposable PostgreSQL, application startup and JPA validation |
| Populated upgrade | Passed | `V23UpgradePostgresTest` snapshots original table rows before V24 and compares them after V24 and V28 |
| Assistant request lifecycle | Passed | Replay, one reply, separate chats sharing quota, deletion, expiry, stale lease, cross-owner isolation, and provider call outside a transaction |
| Frontend | ESLint passed, 6 tests passed, 0 failures, 0 skipped, production build passed | Node request, date-fill, and error recovery tests |
| FastAPI | 40 passed, 0 failures, 0 skipped | pytest, two upstream deprecation warnings. Mock and failure configurations only. |
| Repository API and browser suite | Passed, 0 failed groups, 0 skipped groups | Six logged groups covering role scope, identity lifecycle, ERP/scenario operations, standalone AI, order-to-cash and returns, and Chrome. `verification/phase21/browser.mjs`, `fixtures.sql`, isolated Chrome and loopback failure switch. |

## ERP modules and workflow scope

| Module | Current evidence | Remaining checks |
| --- | --- | --- |
| Products | Catalog tests, seeded ERP item traverses receipt and reporting | Complete browser lifecycle and negative status combinations |
| Categories | Fixture used in inventory value by category. Earlier Chrome verifies create/reopen. | Hierarchy, cycle and status acceptance on current build |
| Suppliers | Existing supplier data used in PO, accepted receipt valuation and Change Supplier model | Full CRUD/browser and deactivation scenarios |
| Customers | Separate Sales Rep fixture reads assigned record and gets 404 on other record | Complete CRUD and reassignment matrix |
| Warehouses | Fixture locations and current API creation used in dispatch/receive | Browser CRUD and concurrent deactivation |
| Purchase Orders | API approve denial, submit, Manager approval, Manager short close, draft cancellation | Full browser workflow and more date/status boundaries |
| Goods Receipts | API post, duplicate rejection, accepted quantity and audit; PostgreSQL concurrency tests | Receipt reversal policy and browser mixed acceptance |
| Inventory | PostgreSQL inventory suite and two-stage transfer API; closing stock count compared | Warehouse-by-record concurrency/browser exercise |
| Price Lists | PostgreSQL and API customer precedence, tier selection and overlap rejection | Expanded browser and override matrix |
| Sales Orders | Sales Rep API confirmation and order-to-cash, PostgreSQL overrides and credit integration | All role and exception cases and a full current browser flow |
| Fulfilment | API and PostgreSQL partial stock issue and replay without duplication | Approved separate pick/pack state model and current browser flow |
| Invoices | Finance API draft and issue, Sales Rep write denial and scoped allocation history | Additional negative allocation and invoice browser cases |
| Payments | API partial allocation, replay and outstanding balance, PostgreSQL sales workflow | Full browser workflow and simultaneous multi-invoice allocations |
| Delivery Plans | API assigned-plan denial and failed-stop completion, Chrome schematic | Controlled retry/replan policy and operational coordination UAT |
| Vehicles | Independent Driver registry denial and registered fixture capacity shown | Coordinator vehicle CRUD/browser and scheduling utilization |
| Returns | Current API Warehouse inspection and restock, Finance approval, original-price credit, duplicate receive denial | Current-build browser flow and broader mixed-disposition verification |
| Demand Planning | Populated and empty AI API behavior, period controls and demand workbook data model | Current browser chart detail with larger fixture set |
| Profitability | Real report endpoint and captured-cost regressions | Representative browser, unknown cost and allocation reviews |
| What-If Scenarios | All six models calculated via API, standalone mock explanation recovery | Detailed metric-by-metric verification across models and extreme inputs |
| Users | Admin API, separate role fixtures, identity lifecycle checks | Broader current browser role editing and profile upload |
| Roles | Admin API; V26 proves no automatic assignment; separate roles exercised | Full action/record Cartesian coverage |
| Audit Log | Manager API found receipt, stock dispatch/receive and delivery outcome/completion events | Exhaustive critical-event inventory |

## Role-by-record checks

Separate single-role users cover Admin, Manager, Purchasing, Warehouse, Sales Rep, Finance, Driver and Delivery Coordinator. A second Driver tests horizontal access. Admin can manage users but has no delivery plan access. Manager, Coordinator, Warehouse and Finance can see permitted plans. Purchasing and Sales Rep cannot list delivery plans. Drivers can list only their own plans and receive 404 for others. Peer-driver stop update and driver-only completion are denied. Sales Rep can read their assigned customer and invoice, but receives no Finance payment history or assistant access. Finance is denied Manager-only AI routes. Assistant integration tests separately verify conversation ownership and manager scenario context.

## Outside this verification

Cross-browser, full keyboard and screen-reader acceptance, load profiling, production deployment, live Claude and geographic routing remain outside current evidence. The local browser test checks desktop, tablet and mobile widths on selected views. Earlier module-opening evidence does not establish business workflow acceptance.
