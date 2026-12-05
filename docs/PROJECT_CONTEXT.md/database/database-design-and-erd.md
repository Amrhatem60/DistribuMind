# Database Design & ERD

> Logical relational model, table catalogue, relationships, constraints, stock ledger logic and financial calculation rules. ERD source pages are also exported as images in `erd/`.

**Source:** `project-documentation.pdf`, pages 27–43. This file is an organized extraction, not a replacement for the source PDF.

## Implemented PostgreSQL schema (V1–V12)

The extracted PDF pages below preserve the original logical proposal. The implemented
schema is defined by the Backend Flyway migrations V1–V12 and the current physical
ERD source at [`erd/distribumind-implemented-v1-v12.mmd`](./erd/distribumind-implemented-v1-v12.mmd).
That schema contains 44 application tables. Do not use the historical PNG exports as
the physical-schema source of truth.

The inventory implementation uses `stock_balances.id` as its primary key and a unique
`(product_id, warehouse_id)` pair; `quantity` is physical on-hand stock, and
`available_qty` is derived as `quantity - reserved_qty`. `avg_cost_known` distinguishes
known costs from legacy stock whose cost was never recorded. V12 preserves quantities
and stored average costs, initializes reservations to zero, and leaves unknown legacy
costs unknown.

`stock_movements.created_by` references `users.id` through an initially `NOT VALID`
foreign key. PostgreSQL enforces it for new writes while preserving possible historical
orphan IDs. Before validating the historical rows, inspect them with:

```sql
SELECT sm.id, sm.created_by
FROM stock_movements sm
LEFT JOIN users u ON u.id = sm.created_by
WHERE sm.created_by IS NOT NULL AND u.id IS NULL;
```

The V12 migration seeds defaults with `ON CONFLICT DO NOTHING`, so existing
operator-configured values are not overwritten. Check and index definitions remain
authoritative in the corresponding migration files.

---

## Source PDF page 27

10 · Relational Database Design (PostgreSQL)                                                                                                           DistribuMind · Project Documentation




 Database: PostgreSQL, accessed through Spring Data JPA / Hibernate with Flyway migrations. The design below is a logical baseline; exact column types, indexes
 and normalization can be refined during implementation. 37 tables in 9 domains.

 10.1 Design principles
 • Use primary keys (UUID recommended) and foreign keys for referential integrity.
 • Use NUMERIC/DECIMAL for money and quantities where fractional units are allowed (BigDecimal in Java).
 • Store timestamps in UTC; display in the configured business timezone.
 • Use soft deactivation for master records; preserve posted transaction history.
 • Use stock_movements as the auditable inventory ledger; maintain stock_balances as a transactionally updated read model.
 • Use status columns with controlled values and audit important transitions.

 10.2 Entity relationship overview
 Core relationships: suppliers 1—many purchase_orders; purchase_orders 1—many purchase_order_items; purchase_orders 1—many goods_receipts; products 1—many
 purchase_order_items and stock_movements; warehouses 1—many stock_movements; customers 1—many sales_orders and invoices; sales_orders 1—many
 sales_order_items; invoices 1—many payment_allocations; payments 1—many payment_allocations; sales_orders 1—many deliveries/returns; delivery_plans 1—many
 delivery_stops; vehicles 1—many delivery_plans over time. The full diagram follows in section 10.7.

 10.3 Core tables
 ★ / NEW marks tables and columns added to the original table list (explained in section 10.6).
  Table                        Domain              Columns (PK · FK · UK marked)                                                                             Purpose
  users                        Identity & Audit    id PK, full_name, email UK, password_hash, is_active, created_at                                          System users.
  roles                        Identity & Audit    id PK, name UK                                                                                            Role definitions.
  user_roles                   Identity & Audit    user_id PK,FK, role_id PK,FK                                                                              Many-to-many user roles.
  audit_events                 Identity & Audit    id PK, user_id FK, action, entity_type, entity_id, summary, created_at                                    Critical action history.
  notifications ★              Identity & Audit    id PK, user_id FK, type, message, is_read, created_at                                                     ★ In-app alerts (low stock, overdue
                                                                                                                                                             invoices).
  categories                   Catalog             id PK, name UK, parent_id FK                                                                              Product grouping (hierarchical).
  units                        Catalog             id PK, code UK, name, decimal_allowed                                                                     Base measurement units.
  products                     Catalog             id PK, sku UK, name, category_id FK, unit_id FK, default_cost, is_active                                  Sellable stock items.
  suppliers                    Procurement         id PK, code UK, name, phone, email, address, is_active                                                    Supplier master data.
  purchase_orders              Procurement         id PK, po_number UK, supplier_id FK, order_date, expected_date, status, total_amount                      Supplier order header.
  purchase_order_items         Procurement         id PK, purchase_order_id FK, product_id FK, ordered_qty, unit_cost, received_qty                          PO line items.
  goods_receipts               Procurement         id PK, receipt_number UK, purchase_order_id FK, warehouse_id FK, received_at, status                      Inbound receipt header.
  goods_receipt_items          Procurement         id PK, goods_receipt_id FK, po_item_id FK, product_id FK, received_qty, accepted_qty                      Inbound receipt lines.
  warehouses                   Inventory           id PK, code UK, name, address, is_active                                                                  Physical stock locations.
  stock_movements              Inventory           id PK, product_id FK, warehouse_id FK, movement_type, quantity_delta, reference_type, reference_id,
                                                   reason, unit_cost, created_by FK, created_at






---

## Source PDF page 28

10 · Relational Database Design (PostgreSQL)                                                                                                                 DistribuMind · Project Documentation




  Table                        Domain              Columns (PK · FK · UK marked)                                                                                   Purpose
  stock_balances               Inventory           id PK, product_id FK, warehouse_id FK, quantity, reserved_qty, avg_cost, avg_cost_known, version, updated_at     Current balance projection.
  stock_transfers              Inventory           id PK, source_warehouse_id FK, destination_warehouse_id FK, status, dispatched_at, received_at                  Inter-warehouse transfer.
  stock_transfer_items         Inventory           id PK, transfer_id FK, product_id FK, quantity                                                                  Transfer lines.
  inventory_reorder_levels     Inventory           id PK, product_id FK, warehouse_id FK, reorder_level, updated_at                                                Low-stock thresholds.
  customers                    Sales & CRM         id PK, code UK, name, contact_name, phone / email, address, credit_limit, sales_rep_id FK, is_active            B2B customer master data.
  price_lists                  Sales & CRM         id PK, name, currency_code, valid_from, valid_to, is_active, customer_id ★ FK                                   Wholesale price schedules
                                                                                                                                                                   (optionally per customer).
  price_list_items             Sales & CRM         id PK, price_list_id FK, product_id FK, min_qty, unit_price                                                     Quantity-break pricing.
  sales_orders                 Sales & CRM         id PK, order_number UK, customer_id FK, sales_rep_id FK, warehouse_id ★ FK, order_date, status, subtotal,       B2B sales header.
                                                   discount_total, total_amount
  sales_order_items            Sales & CRM         id PK, sales_order_id FK, product_id FK, quantity, unit_price, discount, line_total                             Sales order lines.
  invoices                     Finance             id PK, invoice_number UK, customer_id FK, sales_order_id FK, issue_date, due_date, total_amount, amount_paid,   Receivable documents.
                                                   status
  payments                     Finance             id PK, payment_number UK, customer_id FK, payment_date, amount, method, reference, status                       Customer receipts.
  payment_allocations          Finance             id PK, payment_id FK, invoice_id FK, allocated_amount                                                           Payment-to-invoice allocation.
  credit_notes ★               Finance             id PK, credit_note_number UK, invoice_id FK, return_id FK, amount, status                                       ★ Credits issued for returns; reduce
                                                                                                                                                                   invoice balance.
  credit_overrides ★           Finance             id PK, customer_id FK, sales_order_id FK, approved_by FK, reason, created_at                                    ★ Audited manager overrides of
                                                                                                                                                                   credit limit.
  vehicles                     Delivery            id PK, registration_number UK, capacity, capacity_unit, is_active                                               Delivery fleet.
  delivery_plans               Delivery            id PK, plan_number UK, planned_date, vehicle_id FK, driver_user_id FK, status                                   Dispatch plan.
  delivery_stops               Delivery            id PK, plan_id FK, sales_order_id FK, stop_sequence, address_snapshot, status, delivered_at                     Ordered delivery stops.
  returns                      Returns             id PK, return_number UK, customer_id FK, sales_order_id FK, invoice_id FK, status, reason                       Customer return header.
  return_items                 Returns             id PK, return_id FK, product_id FK, quantity, disposition, restock_warehouse_id FK                              Return lines.
  demand_plans                 Planning &          id PK, product_id FK, warehouse_id FK, period_start, period_end, forecast_qty, method, created_by FK            Demand/replenishment estimate.
                               Intelligence
  scenarios                    Planning &          id PK, name, scenario_type, baseline_period, snapshot_at ★, inputs_json, status, ai_summary ★, created_by FK,   What-If scenario definition.
                               Intelligence        created_at
  scenario_results             Planning &          id PK, scenario_id FK, metric_key, baseline_value, scenario_value, delta_value, explanation                     Scenario outputs per metric.
                               Intelligence






---

## Source PDF page 29

10 · Relational Database Design (ERD)                                                                                                      DistribuMind · Project Documentation




 10.7 ERD diagrams
 The following pages show the historical logical database overview (37 tables) and then one detailed ERD per domain with columns, keys and relationships. Crow's-foot
 notation: || exactly one parent, o| optional parent (nullable foreign key), >o zero or many children. Dashed grey boxes in the detailed diagrams are tables owned by
 another domain. The ERD is logical rather than a final migration script; the implementation team should validate optional relationships, deletion rules, status enums
 and the inventory costing method before creating migrations.

  Domain                                 Tables
  Identity & Audit                       users, roles, user_roles, audit_events, notifications
  Catalog                                categories, units, products
  Procurement                            suppliers, purchase_orders, purchase_order_items, goods_receipts, goods_receipt_items
  Inventory                              warehouses, stock_movements, stock_balances, stock_transfers, stock_transfer_items, inventory_reorder_levels
  Sales & CRM                            customers, price_lists, price_list_items, sales_orders, sales_order_items
  Finance                                invoices, payments, payment_allocations, credit_notes, credit_overrides
  Delivery                               vehicles, delivery_plans, delivery_stops
  Returns                                returns, return_items
  Planning & Intelligence                demand_plans, scenarios, scenario_results






---

## Source PDF page 30

10 · ERD — Full Database Overview                                                                                                                                                                   DistribuMind · Project Documentation



  Historical proposal: 37 tables in 9 domains, grouped by colour. The implemented V1–V12 schema has 44 tables and is represented by the Mermaid ERD linked above.




Domains:          Identity & Audit          Catalog          Procurement            Inventory           Sales & CRM          Finance           Delivery          Returns    Planning & Intelligence

Relationship ends: || exactly one parent    o| optional parent (nullable FK)   >o zero or many children.    Line direction: parent → child (child holds the foreign key).



---

## Source PDF page 31

10.7.1 · ERD — Identity & Audit (5 tables)                                                           DistribuMind · Project Documentation



   Users and roles (many-to-many through user_roles), an audit trail for critical actions, and in-app notifications
   such as low-stock alerts. Passwords are stored only as hashes.




Dashed grey boxes = tables from other domains. PK = primary key · FK = foreign key · UK = unique. ★ / NEW = added to the original design.



---

## Source PDF page 32

10.7.2 · ERD — Catalog (3 tables)                                                                    DistribuMind · Project Documentation



   Products with a unique SKU, hierarchical categories (categories.parent_id references itself) and base units of
   measure.




Dashed grey boxes = tables from other domains. PK = primary key · FK = foreign key · UK = unique. ★ / NEW = added to the original design.



---

## Source PDF page 33

10.7.3 · ERD — Procurement (5 tables)                                                                                                    DistribuMind · Project Documentation



   Suppliers → purchase orders → PO lines. Goods receipts are recorded against PO lines, so one PO can be received in several shipments (partial receipts).




Dashed grey boxes = tables from other domains. PK = primary key · FK = foreign key · UK = unique. ★ / NEW = added to the original design.



---

## Source PDF page 34

10.7.4 · ERD — Inventory (6 tables)                                                                  DistribuMind · Project Documentation



   stock_movements is the immutable ledger and the source of truth; stock_balances is a transactionally
   maintained projection per product + warehouse. Transfers always have two different warehouses; inventory_reorder_levels
   drive low-stock alerts.




Dashed grey boxes = tables from other domains. PK = primary key · FK = foreign key · UK = unique. ★ / NEW = added to the original design.



---

## Source PDF page 35

10.7.5 · ERD — Sales & CRM (5 tables)                                                                                                       DistribuMind · Project Documentation



   B2B customers with credit limit and assigned sales representative, price lists with quantity breaks (optionally customer-specific), and sales orders that are fulfilled from
   a warehouse.




Dashed grey boxes = tables from other domains. PK = primary key · FK = foreign key · UK = unique. ★ / NEW = added to the original design.



---

## Source PDF page 36

10.7.6 · ERD — Finance (5 tables)                                                                                                        DistribuMind · Project Documentation



   Invoices and payments are linked through payment_allocations (many-to-many). Invoice balance = total − allocated payments − approved credit notes. Credit
   overrides keep an audit of manager approvals.




Dashed grey boxes = tables from other domains. PK = primary key · FK = foreign key · UK = unique. ★ / NEW = added to the original design.



---

## Source PDF page 37

10.7.7 · ERD — Delivery (3 tables)                                                                                                         DistribuMind · Project Documentation



   Vehicles, delivery plans (date, vehicle, driver) and ordered stops that point to sales orders. The address is copied into each stop as a snapshot.




Dashed grey boxes = tables from other domains. PK = primary key · FK = foreign key · UK = unique. ★ / NEW = added to the original design.



---

## Source PDF page 38

10.7.8 · ERD — Returns (2 tables)                                                                                                        DistribuMind · Project Documentation



   A return always references the original sale (and the invoice when available). Each line records the disposition (restockable, damaged, rejected) and the warehouse for
   restocking.




Dashed grey boxes = tables from other domains. PK = primary key · FK = foreign key · UK = unique. ★ / NEW = added to the original design.



---

## Source PDF page 39

10.7.9 · ERD — Planning & Intelligence (3 tables)                                                                                        DistribuMind · Project Documentation



   Demand plans (period, method, forecast) and What-If scenarios with their inputs, data-snapshot time and per-metric results (baseline, scenario, delta, explanation).




Dashed grey boxes = tables from other domains. PK = primary key · FK = foreign key · UK = unique. ★ / NEW = added to the original design.



---

## Source PDF page 40

10 · Relational Database Design (ERD)                                                                 DistribuMind · Project Documentation






---

## Source PDF page 41

10 · Relational Database Design (relationships)                                                                                                            DistribuMind · Project Documentation




 10.4 Relationship catalogue (60 foreign keys)
 Every foreign key in the model. Parent side is always “one”; a nullable FK means the parent is optional. Foreign keys use RESTRICT for posted transactional references; CASCADE only for
 dependent draft-only records where safe.
  #      Parent (1)                                  Child (many)                                 FK column in child                      Parent required?
  1      users                                       user_roles                                   user_id                                 Yes
  2      roles                                       user_roles                                   role_id                                 Yes
  3      users                                       audit_events                                 user_id                                 No — nullable FK
  4      users                                       notifications                                user_id                                 Yes
  5      categories                                  categories                                   parent_id                               No — nullable FK
  6      categories                                  products                                     category_id                             Yes
  7      units                                       products                                     unit_id                                 Yes
  8      suppliers                                   purchase_orders                              supplier_id                             Yes
  9      purchase_orders                             purchase_order_items                         purchase_order_id                       Yes
  10     products                                    purchase_order_items                         product_id                              Yes
  11     purchase_orders                             goods_receipts                               purchase_order_id                       Yes
  12     warehouses                                  goods_receipts                               warehouse_id                            Yes
  13     goods_receipts                              goods_receipt_items                          goods_receipt_id                        Yes
  14     purchase_order_items                        goods_receipt_items                          po_item_id                              Yes
  15     products                                    goods_receipt_items                          product_id                              Yes
  16     products                                    stock_movements                              product_id                              Yes
  17     warehouses                                  stock_movements                              warehouse_id                            Yes
  18     users                                       stock_movements                              created_by                              Yes
  19     products                                    stock_balances                               product_id                              Yes
  20     warehouses                                  stock_balances                               warehouse_id                            Yes
  21     warehouses                                  stock_transfers                              source_warehouse_id                     Yes
  22     warehouses                                  stock_transfers                              destination_warehouse_id                Yes
  23     stock_transfers                             stock_transfer_items                         transfer_id                             Yes
  24     products                                    stock_transfer_items                         product_id                              Yes
  25     products                                    inventory_reorder_levels                    product_id                              Yes
  26     warehouses                                  inventory_reorder_levels                    warehouse_id                            Yes
  27     users                                       customers                                    sales_rep_id                            No — nullable FK
  28     customers                                   price_lists                                  customer_id                             No — nullable FK
  29     price_lists                                 price_list_items                             price_list_id                           Yes
  30     products                                    price_list_items                             product_id                              Yes
  31     customers                                   sales_orders                                 customer_id                             Yes
  32     users                                       sales_orders                                 sales_rep_id                            No — nullable FK
  33     warehouses                                  sales_orders                                 warehouse_id                            No — nullable FK





---

## Source PDF page 42

10 · Relational Database Design (relationships)                                                                                           DistribuMind · Project Documentation




  #      Parent (1)                                  Child (many)                                 FK column in child     Parent required?
  34     sales_orders                                sales_order_items                            sales_order_id         Yes
  35     products                                    sales_order_items                            product_id             Yes
  36     customers                                   invoices                                     customer_id            Yes
  37     sales_orders                                invoices                                     sales_order_id         No — nullable FK
  38     customers                                   payments                                     customer_id            Yes
  39     payments                                    payment_allocations                          payment_id             Yes
  40     invoices                                    payment_allocations                          invoice_id             Yes
  41     invoices                                    credit_notes                                 invoice_id             Yes
  42     returns                                     credit_notes                                 return_id              No — nullable FK
  43     customers                                   credit_overrides                             customer_id            Yes
  44     sales_orders                                credit_overrides                             sales_order_id         No — nullable FK
  45     users                                       credit_overrides                             approved_by            Yes
  46     vehicles                                    delivery_plans                               vehicle_id             No — nullable FK
  47     users                                       delivery_plans                               driver_user_id         No — nullable FK
  48     delivery_plans                              delivery_stops                               plan_id                Yes
  49     sales_orders                                delivery_stops                               sales_order_id         Yes
  50     customers                                   returns                                      customer_id            Yes
  51     sales_orders                                returns                                      sales_order_id         Yes
  52     invoices                                    returns                                      invoice_id             No — nullable FK
  53     returns                                     return_items                                 return_id              Yes
  54     products                                    return_items                                 product_id             Yes
  55     warehouses                                  return_items                                 restock_warehouse_id   No — nullable FK
  56     products                                    demand_plans                                 product_id             Yes
  57     warehouses                                  demand_plans                                 warehouse_id           Yes
  58     users                                       demand_plans                                 created_by             Yes
  59     users                                       scenarios                                    created_by             Yes
  60     scenarios                                   scenario_results                             scenario_id            Yes






---

## Source PDF page 43

10 · Relational Database Design (rules)                                                                                                 DistribuMind · Project Documentation




 10.5 Constraints & indexes
 • Unique indexes: users.email; products.sku; suppliers.code; customers.code; warehouses.code; document numbers (po_number, receipt_number, order_number,
    invoice_number, payment_number, transfer_number, plan_number, return_number); vehicles.registration_number.
 • Primary keys: stock_balances(id), user_roles(user_id, role_id); stock_balances also has a unique (product_id, warehouse_id) constraint.
 • Foreign keys: RESTRICT for posted transactional references; CASCADE only for dependent draft-only records where safe.
 • Indexes: stock_movements(product_id, warehouse_id, created_at); sales_orders(customer_id, order_date); invoices(customer_id, due_date, status);
    purchase_orders(supplier_id, order_date); delivery_stops(plan_id, stop_sequence).
 • CHECK constraints: non-negative available-stock reservation bound; positive ordered/transferred/returned quantities; non-negative credit limits; valid dates; non-negative payment allocations; source_warehouse_id ≠ destination_warehouse_id.
 • Use database transactions when posting receipts, transfers, fulfilments, returns and payment allocations.

 10.6 Inventory ledger logic & additions to the original design
 Each stock event writes one or more stock_movements. Receipt = positive quantity at the receiving warehouse; fulfilment = negative quantity at the shipping
 warehouse; transfer dispatch/receipt = negative source and positive destination (or an explicit in-transit location); accepted return = positive quantity at the restock
 warehouse. The stock balance is the sum of posted movements, adjusted for reservations if reservations are implemented.

  Added item ★                                  Why it is needed
  credit_notes (table)                          Invoice balance formula subtracts approved credit notes; returns create them.
  credit_overrides (table)                      API has POST /customers/{id}/credit-overrides and manager overrides must be audited.
  notifications (table)                         In-app alerts (low stock, overdue invoices) are in scope; email is optional.
  price_lists.customer_id                       Customer-specific prices (FR-011); NULL = general price list.
  sales_orders.warehouse_id                     Fulfilment must know which warehouse issues the stock.
  scenarios.snapshot_at                         Scenario results must be reproducible for the same data snapshot (FR-024).
  scenarios.ai_summary                          Stores the Claude explanation next to the scenario.


 10.8 Financial calculation logic
 • Line net amount = quantity × unit price − line discount.
 • Order net amount = sum of line net amounts − order-level discount + applicable charges.
 • Invoice outstanding = invoice total − allocated payments − approved credit notes.
 • Gross profit = net sales − cost of goods sold. Delivery and return costs may be separately allocated for contribution margin.
 • The implemented inventory costing method is weighted-average cost per product/warehouse, recalculated on goods receipt. Supervisor/business-owner approval remains an open release decision; see the approval register.



