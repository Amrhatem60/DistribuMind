# Project Brief & Product Requirements (PRD)

> Project objectives, scope, functional and non-functional requirements, business rules, edge cases and metrics.

**Source:** `project-documentation.pdf`, pages 8–14. This file is an organized extraction, not a replacement for the source PDF.


---

## Source PDF page 8

04 · Project Brief                                                                                                                              DistribuMind · Project Documentation




 Executive summary
 The Wholesale & Distribution ERP is a web application for managing the main operating cycle of a distributor: procure products from suppliers, receive and store stock,
 sell to business customers, fulfil orders, issue invoices, track payments and customer credit, plan deliveries, and process returns. A Decision Intelligence module uses
 the resulting data to provide KPI reporting and What-If scenario comparisons.

 Problem
 Disconnected records make it hard to know the true stock position, the status of customer orders, outstanding receivables, delivery performance and actual
 profitability. This limits operational coordination and makes decisions depend on incomplete information.

 Proposed solution
 A modular ERP with a shared relational database, role-based access, consistent transaction workflows and a management dashboard. The initial release focuses on
 core workflows and provides transparent decision scenarios based on configurable assumptions.

 Target users
 Owners/Managers; Purchasing Officers; Warehouse Officers; Sales Representatives; Finance Officers; Delivery Coordinators; System Administrators.

 Project objectives
 • Centralize product, supplier, customer, warehouse and operational records.
 • Track stock movements and balances by warehouse.
 • Manage B2B orders, wholesale prices, credit exposure, invoices and payments.
 • Coordinate deliveries, routes and vehicle assignment at a basic operational level.
 • Measure product, order and customer profitability using recorded costs.
 • Support management decisions with KPIs and What-If comparisons.

 Initial success indicators
  Metric                                 Definition / measurement
  Order processing time                  Average time from order creation to confirmed fulfilment.
  Inventory accuracy                     Counted quantity compared with system on-hand quantity.
  Stockout rate                          Share of product-location periods with unavailable stock when demand exists.
  On-time delivery rate                  Delivered orders completed on or before planned delivery date ÷ delivered orders.
  Overdue receivables                    Total unpaid invoice amount past due date.
  Gross margin visibility                Share of completed sales orders with revenue and cost data available.
  Scenario usefulness                    Percentage of evaluated scenarios where users can explain inputs, assumptions and outcome differences.






---

## Source PDF page 9

04 · Project Brief                                                                                                                                             DistribuMind · Project Documentation




 Scope boundaries
  In scope                                                                                          Out of scope for initial release
  Core procurement, stock, sales, credit, invoicing, delivery and returns workflows.                Manufacturing, retail POS and public e-commerce marketplace.
  Multiple warehouses, transfers and reorder alerts.                                                Live GPS/telematics and advanced fleet maintenance.
  Basic route planning and vehicle assignment.                                                      Algorithmic vehicle routing optimization.
  KPI dashboards, configurable What-If scenarios and AI explanations of results.                    Black-box AI predictions or automatic decisions.
  Basic financial tracking for invoices, payments and costs.                                        Full statutory accounting, tax filing and regulatory certification.


   Assumptions and risks
   Assumptions: single company; English-first interface; EGP default; web deployment; seeded/demo data; no mandatory external integrations beyond the Claude API.
   Risks: scope expansion, data quality, transaction consistency, incorrect cost allocation, ambiguous credit policy and insufficient time for testing.






---

## Source PDF page 10

05 · Product Requirements Document                                                                                                                          DistribuMind · Project Documentation




 Status: Draft — discovery baseline prepared; pending team and supervisor approval.

 5.1 Background & problem
 Wholesale distributors coordinate supplier purchasing, warehouse stock, B2B sales, customer credit, invoices and deliveries. When these activities are recorded
 separately, the business can experience inaccurate stock, delayed fulfilment, weak collection visibility, unnecessary transport cost and incomplete profitability
 analysis. The product provides a unified workflow and a decision-support view.

 5.2 Goals / non-goals
  Goals                                                                                             Non-goals
  Maintain accurate products, suppliers, customers and warehouse records.                           Replace a full accounting/ERP suite for every industry.
  Record purchases, receipts, sales, stock transfers and returns.                                   Support manufacturing, retail POS or online marketplace selling.
  Control customer credit and track invoices/payments.                                              Provide credit scoring or automatic lending decisions.
  Coordinate deliveries and basic route plans.                                                      Provide live vehicle GPS tracking or advanced route optimization.
  Analyze profitability and compare What-If scenarios.                                              Guarantee forecast accuracy or autonomously execute recommendations.


 5.3 Personas & user types
  User type                       Main responsibilities                                                             Typical permissions
  System Administrator            Users, roles, master settings and audit access.                                   Manage users, roles and configuration.
  Owner / Manager                 Business overview, approvals, KPIs and scenarios.                                 Read cross-module data; approve selected actions; run analysis.
  Purchasing Officer              Suppliers, purchase orders and receiving coordination.                            Create/edit purchase orders; view supplier records.
  Warehouse Officer               Goods receipt, stock levels, transfers and returns.                               Record receipts, movements and stock counts.
  Sales Representative            Customer records, prices and sales orders.                                        Create orders for assigned customers; view order status.
  Finance Officer                 Invoices, payments, credit exposure and cost records.                             Issue invoices; record payments; view balances.
  Delivery Coordinator            Dispatch, routes, vehicles and delivery status.                                   Plan deliveries; assign vehicles; update delivery status.


 5.4 Scope
 In scope: authentication and role permissions; product/category/unit master data; suppliers and purchase orders; receiving; warehouses and stock ledger; transfers;
 reorder thresholds; customers and sales representatives; wholesale price lists; customer credit limits; sales orders and fulfilment; invoices and payment allocation;
 delivery planning and vehicle assignment; returns; demand planning summaries; profitability; KPI dashboards; What-If scenario creation and comparison; AI
 explanation of scenario results; audit trail for critical operations.
 Out of scope: manufacturing/BOM; consumer POS; marketplace storefront; customer self-service portal; supplier portal; payroll; full general ledger; tax/e-invoicing
 certification; payment gateway processing; live GPS; advanced route optimization; machine-learning demand forecasting in the MVP.






---

## Source PDF page 11

05 · Product Requirements Document                                                                                                                                  DistribuMind · Project Documentation




 5.5 Functional requirements
  ID         Requirement                                Actor             Priority   Acceptance criteria                                                                              Dependencies
  FR-001     Authenticate users and enforce             All users         Must       Valid credentials create a session/token; unauthorized roles cannot access restricted            User and Role
             role-based permissions.                                                 actions.
  FR-002     Manage products, categories, units and     Admin, Manager    Must       A product has a unique SKU, name, unit and active status; invalid duplicates are rejected.       Authentication
             SKU codes.
  FR-003     Manage suppliers and supplier contact      Purchasing        Must       Authorized users can create, view, update and deactivate suppliers.                              Authentication
             details.
  FR-004     Create and manage purchase orders.         Purchasing        Must       PO has supplier, lines, quantities, agreed cost and status; totals are calculated server-side.   Products, Suppliers
  FR-005     Record goods received against purchase     Warehouse         Must       Receipt quantities update stock ledger and warehouse balances; over-receipt follows              PO, Warehouse
             orders.                                                                 configured rule.
  FR-006     Manage multiple warehouses and             Admin,            Must       Stock is visible by warehouse; inactive warehouses cannot receive new transactions.              Authentication
             locations.                                 Warehouse
  FR-007     Track stock movements and current          Warehouse,        Must       Every receipt, issue, transfer and return creates an immutable stock movement record.            Products, Warehouses
             balances.                                  Manager
  FR-008     Transfer stock between warehouses.         Warehouse         Must       Transfer has source, destination, items and status; stock is deducted/added only at defined      Stock ledger
                                                                                     posting stages.
  FR-009     Configure reorder levels and show          Warehouse,        Should     Alert appears when available stock is at or below the product-warehouse threshold.               Stock balances
             low-stock alerts.                          Manager
  FR-010     Manage customers and assigned sales        Sales, Manager    Must       Customer profile stores contact, status, credit limit and representative assignment.             Users
             representatives.
  FR-011     Maintain wholesale price lists and         Sales, Manager    Must       Order line price resolves from an active price rule; authorized override is logged.              Products, Customers
             customer-specific prices.
  FR-012     Create and manage B2B sales orders.        Sales             Must       Order stores customer, lines, quantities, prices, discounts and status; stock/credit checks      Customers, Products,
                                                                                     are shown.                                                                                       Pricing
  FR-013     Fulfil sales orders and reserve/issue      Warehouse         Must       Fulfilment cannot exceed available/reserved quantity; posted issue updates stock ledger.         Sales order, Stock
             stock.
  FR-014     Apply customer credit limits and track     Sales, Finance    Must       Order confirmation warns or blocks when exposure exceeds limit according to configured           Customer, Invoices,
             exposure.                                                               policy.                                                                                          Payments
  FR-015     Generate invoices and track due            Finance           Must       Invoice totals are server-calculated; balance equals invoice total less allocated                Sales order
             dates/balances.                                                         payments/credits.
  FR-016     Record customer payments and allocate      Finance           Must       Payment amount and allocations are validated; remaining balance and overdue status               Invoices, Customers
             them to invoices.                                                       update correctly.
  FR-017     Plan deliveries and assign orders,         Delivery          Should     A delivery plan has date, stop sequence, vehicle and assigned driver; capacity warning is        Orders, Fleet
             vehicles and drivers.                      Coordinator                  displayed.
  FR-018     Manage delivery vehicles and basic fleet   Delivery          Should     Vehicle has registration identifier, capacity and active status; inactive vehicle cannot be      Authentication
             details.                                   Coordinator                  assigned.
  FR-019     Record delivery status and                 Delivery          Should     Status transitions are validated and timestamps are recorded.                                    Delivery plan
             proof-of-delivery reference.               Coordinator






---

## Source PDF page 12

05 · Product Requirements Document                                                                                                                                  DistribuMind · Project Documentation




  ID         Requirement                                 Actor              Priority   Acceptance criteria                                                                          Dependencies
  FR-020     Process customer returns and                Warehouse,         Must       Return references original order/invoice; accepted quantities and stock disposition are      Sales order, Stock
             restock/disposition outcomes.               Finance                       recorded.
  FR-021     Summarize historical demand and             Manager,           Could      Summary uses recorded sales history and displays the period and calculation method.          Sales, Stock
             suggest replenishment quantities.           Purchasing
  FR-022     Calculate product, order and customer       Manager, Finance   Must       Revenue, discounts, cost and allocated delivery/return costs are visible with calculation    Orders, Costs, Delivery
             profitability.                                                            basis.
  FR-023     Display operational and financial KPIs.     Manager            Must       Dashboard filters by date and warehouse; each KPI has a clear definition.                    Operational data
  FR-024     Create What-If scenarios and compare        Manager            Must       Scenario stores inputs, assumptions, outputs and baseline; results are reproducible for      KPI data, Rules
             with baseline.                                                            same inputs/data snapshot.
  FR-025     Record audit events for critical business   Admin, Manager     Should     Create/update/post/cancel actions capture actor, timestamp, entity and action summary.       All modules
             actions.
  FR-026 ★   Explain scenario and KPI results in plain   Manager            Should     Explanation is labelled AI-generated, stored with the scenario, and shown next to formulas   FR-023, FR-024, AI
             language using the AI service.                                            and assumptions; scenario still works if AI is unavailable.                                  service
 Priority legend: Must = required for the core release; Should = valuable if time permits; Could = optional enhancement. ★ = requirement added to cover the AI layer.

 5.6 Non-functional requirements
  ID              Quality attribute            Requirement
  NFR-01          Security                     Passwords must be hashed (BCrypt); endpoints must enforce authentication and role-based authorization (Spring Security); secrets must not be
                                               committed.
  NFR-02          Data integrity               Use database transactions for posting receipts, transfers, fulfilments, payments and returns.
  NFR-03          Performance                  For the academic demo dataset, common list/detail operations should normally respond within 2 seconds under expected single-classroom load
                                               (target to validate).
  NFR-04          Usability                    Common workflows should use consistent forms, validation messages, status labels and searchable tables.
  NFR-05          Availability                 The system should recover from application restart without losing committed database transactions.
  NFR-06          Maintainability              Use layered modules, typed DTOs, centralized error handling and automated tests for business rules.
  NFR-07          Auditability                 Critical stock, price, credit, invoice and payment actions must retain actor and timestamp history.
  NFR-08          Backup & recovery            Provide a documented database backup and restore procedure for the demo environment.
  NFR-09          Compatibility                Support current major desktop browsers; responsive layout should remain usable on tablet-sized screens.
  NFR-10          Explainability               Decision scenarios must display input assumptions, formula descriptions and limitations.
  NFR-11 ★        AI safety                    The AI service receives no personal data, has a timeout and fallback, never writes operational data and never approves actions.


 5.7 Business rules
 • Each product has a unique SKU. Quantities are stored in a defined base unit; conversions must be explicit if supported.
 • Stock is tracked per product and warehouse. Stock movements are the source of truth; balances are derived or maintained transactionally.
 • Posted stock movements cannot be silently edited or deleted. Corrections use reversal/adjustment entries with a reason.




---

## Source PDF page 13

05 · Product Requirements Document                                                                                                                     DistribuMind · Project Documentation




 • A transfer has a source and destination warehouse; the same warehouse cannot be both.
 • A sales order cannot be fulfilled beyond its remaining quantity. Backorders are a configurable policy and may be deferred.
 • Customer credit exposure = unpaid receivables + confirmed but not yet invoiced orders (if enabled by policy). The exact policy is configurable/TBD.
 • Invoice balance = invoice total − allocated payments − approved credit notes.
 • A return must reference an original sale. Returned goods are classified as restockable, damaged or rejected.
 • Profitability must distinguish revenue, discounts, product cost and allocated delivery/return costs. Allocation method must be disclosed.
 • What-If results are estimates, not posted transactions; running a scenario must never change live inventory, invoices or orders.

 5.8 Edge cases
  Case                                                  Expected system behavior
  Insufficient stock                                    Prevent fulfilment or show permitted backorder path; do not allow negative stock by default.
  Duplicate SKU / supplier code                         Reject duplicate active identifiers with a clear validation message.
  Concurrent order fulfilment                           Lock or atomically validate available stock to prevent overselling.
  PO received in multiple shipments                     Allow partial receipts and keep remaining quantity open.
  Customer exceeds credit limit                         Warn or block according to customer/company policy; record any manager override.
  Partial payment                                       Allocate payment partially and retain outstanding invoice balance.
  Payment exceeds invoice balance                       Reject or store unapplied customer credit only if that feature is explicitly implemented.
  Return exceeds sold quantity                          Reject the excess unless an authorized exception process exists.
  Vehicle capacity exceeded                             Show warning and prevent dispatch unless authorized override is configured.
  Cancelled order after reservation                     Release reserved stock and record cancellation reason.
  Scenario data changes later                           Store data snapshot/time and scenario inputs so results can be interpreted.
  Warehouse becomes inactive with stock                 Block deactivation or require stock to be transferred/adjusted first.
  AI service unavailable ★                              Scenario numbers and formulas are still shown; the explanation is marked unavailable and can be retried.






---

## Source PDF page 14

05 · Product Requirements Document                                                                                                                           DistribuMind · Project Documentation




 5.9 Integrations
  Integration                                MVP decision                    Notes
  Claude API (via AI service) ★              Included                        Used only to explain scenario/KPI results; called from the FastAPI service, never from the browser.
  Maps / geocoding                           Optional / TBD                  Can display route stops; manual route sequence is sufficient for MVP.
  Email / notifications                      Optional                        In-app alerts are sufficient initially; email can be added through an adapter.
  Accounting software                        Out of scope                    Internal invoice/payment tracking only; no general ledger sync.
  Payment gateway                            Out of scope                    Record payments manually; no card data is stored.
  Barcode scanner                            Optional                        Treat as keyboard input for SKU lookup if hardware is available.
  External tax/e-invoice service             Out of scope / validation       Do not claim legal compliance without jurisdiction-specific review.
                                             needed


 5.10 Analytics & success metrics
  KPI                             Suggested definition                                                                            Decision use
  Sales revenue                   Sum of posted sales invoice/order net amounts for period.                                       Price changes, customer growth.
  Gross profit                    Net sales − cost of goods sold.                                                                 Product/customer profitability.
  Gross margin %                  Gross profit ÷ net sales × 100.                                                                 Discount and wholesale price evaluation.
  Inventory turnover              Cost of goods sold ÷ average inventory value.                                                   Purchasing and stock policy.
  Stockout frequency              Count of stockout events per product/warehouse.                                                 Reorder level and demand planning.
  On-time delivery %              On-time completed deliveries ÷ completed deliveries × 100.                                      Fleet and route decisions.
  Average delivery cost           Recorded delivery cost ÷ completed deliveries.                                                  Vehicle and route decisions.
  Receivables aging               Outstanding balances grouped by days overdue.                                                   Credit limit and collection decisions.
  Return rate                     Returned sold quantity/value ÷ sold quantity/value.                                             Supplier/product quality and sales quality.
  Forecast vs actual              Actual demand compared with demand plan.                                                        Improve replenishment assumptions.



