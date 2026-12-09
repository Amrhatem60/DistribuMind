# 01 · Schema Delta v1.1

**Status:** Approved by team (4 Dec 2026) · **Applies to:** `Flyway V1__init.sql` (written once, after this delta)
**Result:** 37 tables → **44 tables**. After V1 is merged nobody edits it; every change is `V2__...`, `V3__...`.

**Implementation mapping:** This document records the approved business target, not the
physical naming of the subsequently versioned schema. The implemented physical schema
is defined by Backend migrations V1–V12 and
[`database-design-and-erd.md`](../database/database-design-and-erd.md). In particular,
the implementation keeps `stock_balances.quantity` and its surrogate `id`, adds
`reserved_qty`, and records whether an average cost is known so legacy inventory is not
assigned a fabricated cost.

## 0. Confirmed decisions

| # | Decision |
|---|---|
| D1 | Fulfilment is a separate document: `fulfilments` + `fulfilment_items`. |
| D2 | `avg_cost` lives in `stock_balances` and is recalculated at every posted receipt (BR-21). |
| D3 | Reservation is ON by default (`system_settings.reservation_enabled = true`). Stock is reserved at order confirm. |
| D4 | Invoice is created only from fulfilled quantities; one order may have several invoices (BR-37). |
| D5 (proposed) | JWT access token 15 min, refresh token 7 days with rotation (old token revoked when a new one is issued). |

## 1. New tables (7)

```sql
CREATE TABLE fulfilments (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  fulfilment_number varchar(30) NOT NULL UNIQUE,
  sales_order_id    uuid NOT NULL REFERENCES sales_orders(id) ON DELETE RESTRICT,
  warehouse_id      uuid NOT NULL REFERENCES warehouses(id)   ON DELETE RESTRICT,
  fulfilled_by      uuid NOT NULL REFERENCES users(id)        ON DELETE RESTRICT,
  fulfilled_at      timestamptz NOT NULL DEFAULT now(),
  status            varchar(20) NOT NULL DEFAULT 'POSTED'
                    CHECK (status IN ('POSTED','REVERSED')),
  created_at        timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE fulfilment_items (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  fulfilment_id       uuid NOT NULL REFERENCES fulfilments(id)       ON DELETE RESTRICT,
  sales_order_item_id uuid NOT NULL REFERENCES sales_order_items(id) ON DELETE RESTRICT,
  product_id          uuid NOT NULL REFERENCES products(id)          ON DELETE RESTRICT,
  quantity            numeric(14,3) NOT NULL CHECK (quantity > 0),
  unit_cost           numeric(14,4) NOT NULL CHECK (unit_cost >= 0)  -- avg cost at posting time (COGS)
);
CREATE INDEX ix_fulfilment_items_soi ON fulfilment_items(sales_order_item_id);

CREATE TABLE invoice_items (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  invoice_id          uuid NOT NULL REFERENCES invoices(id)          ON DELETE RESTRICT,
  fulfilment_item_id  uuid NOT NULL REFERENCES fulfilment_items(id)  ON DELETE RESTRICT,
  product_id          uuid NOT NULL REFERENCES products(id)          ON DELETE RESTRICT,
  quantity            numeric(14,3) NOT NULL CHECK (quantity > 0),
  unit_price          numeric(14,2) NOT NULL CHECK (unit_price >= 0),
  line_total          numeric(14,2) NOT NULL
);
CREATE INDEX ix_invoice_items_invoice ON invoice_items(invoice_id);

CREATE TABLE refresh_tokens (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash  varchar(128) NOT NULL UNIQUE,
  expires_at  timestamptz NOT NULL,
  revoked_at  timestamptz,
  replaced_by uuid REFERENCES refresh_tokens(id),
  created_at  timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE idempotency_keys (
  key           varchar(100) PRIMARY KEY,
  user_id       uuid NOT NULL REFERENCES users(id),
  endpoint      varchar(200) NOT NULL,
  request_hash  varchar(128) NOT NULL,
  response_json jsonb,
  created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_idem_created ON idempotency_keys(created_at);

CREATE TABLE system_settings (
  key         varchar(100) PRIMARY KEY,
  value       varchar(500) NOT NULL,
  description text,
  updated_by  uuid REFERENCES users(id),
  updated_at  timestamptz NOT NULL DEFAULT now()
);
INSERT INTO system_settings(key,value,description) VALUES
 ('over_receipt_tolerance_pct','0','BR-11 max % received above ordered'),
 ('reservation_enabled','true','BR-29 reserve stock at order confirm'),
 ('max_discount_pct','10','BR-25 discount above this needs Manager approval'),
 ('default_payment_terms_days','30','BR-38 default invoice terms'),
 ('allow_vehicle_overload_override','false','BR-46');

CREATE TABLE document_sequences (
  doc_type   varchar(30) NOT NULL,          -- PO, GRN, TRF, SO, FUL, INV, PAY, DLV, RET, CN
  year       int NOT NULL,
  prefix     varchar(10) NOT NULL,
  next_value bigint NOT NULL DEFAULT 1,
  PRIMARY KEY (doc_type, year)
);
-- Usage (inside the posting transaction):
-- SELECT next_value FROM document_sequences WHERE doc_type=? AND year=? FOR UPDATE;
-- then UPDATE next_value = next_value + 1.  Format: PO-2026-000001
```

## 2. New columns on existing tables

```sql
-- Sales & CRM
ALTER TABLE customers          ADD COLUMN payment_terms_days int NOT NULL DEFAULT 30 CHECK (payment_terms_days >= 0);
ALTER TABLE sales_orders       ADD COLUMN payment_type varchar(10) NOT NULL DEFAULT 'CREDIT' CHECK (payment_type IN ('CASH','CREDIT')),
                               ADD COLUMN required_date date,
                               ADD COLUMN version bigint NOT NULL DEFAULT 0;
ALTER TABLE sales_order_items  ADD COLUMN reserved_qty  numeric(14,3) NOT NULL DEFAULT 0 CHECK (reserved_qty  >= 0),
                               ADD COLUMN fulfilled_qty numeric(14,3) NOT NULL DEFAULT 0 CHECK (fulfilled_qty >= 0),
                               ADD COLUMN invoiced_qty  numeric(14,3) NOT NULL DEFAULT 0 CHECK (invoiced_qty  >= 0),
                               ADD COLUMN returned_qty  numeric(14,3) NOT NULL DEFAULT 0 CHECK (returned_qty  >= 0),
                               ADD COLUMN unit_cost_snapshot numeric(14,4),
                               ADD CONSTRAINT ck_soi_qty CHECK (fulfilled_qty <= quantity
                                 AND invoiced_qty <= fulfilled_qty AND returned_qty <= fulfilled_qty);

-- Inventory
ALTER TABLE stock_balances     ADD COLUMN avg_cost numeric(14,4) NOT NULL DEFAULT 0,
                               ADD COLUMN version bigint NOT NULL DEFAULT 0,
                               ADD CONSTRAINT ck_sb_qty CHECK (on_hand_qty >= 0 AND reserved_qty >= 0 AND reserved_qty <= on_hand_qty);
ALTER TABLE stock_movements    ADD COLUMN unit_cost numeric(14,4),
                               ADD COLUMN reason text;   -- required by service for ADJUSTMENT / REVERSAL
ALTER TABLE stock_transfers    ADD COLUMN dispatched_at timestamptz, ADD COLUMN received_at timestamptz,
                               ADD COLUMN dispatched_by uuid REFERENCES users(id),
                               ADD COLUMN received_by   uuid REFERENCES users(id);

-- Catalog (for vehicle capacity, BR-46)
ALTER TABLE products           ADD COLUMN weight numeric(12,3), ADD COLUMN volume numeric(12,3);

-- Finance
ALTER TABLE invoices           ADD COLUMN version bigint NOT NULL DEFAULT 0;  -- amount_paid is a cached value only
ALTER TABLE payments           ADD COLUMN version bigint NOT NULL DEFAULT 0;

-- Delivery
ALTER TABLE delivery_plans     ADD COLUMN delivery_cost numeric(14,2) CHECK (delivery_cost >= 0);
ALTER TABLE delivery_stops     ADD COLUMN fulfilment_id uuid REFERENCES fulfilments(id);

-- Returns
ALTER TABLE return_items       ADD COLUMN sales_order_item_id uuid NOT NULL REFERENCES sales_order_items(id),
                               ADD COLUMN reason text;

-- Audit (optional detail)
ALTER TABLE audit_events       ADD COLUMN before_json jsonb, ADD COLUMN after_json jsonb;
```

> In the real `V1__init.sql`, merge these columns directly into each `CREATE TABLE` instead of `ALTER`. The ALTER form above is only to show what changed.

## 3. Updated relationship list (new FKs)

| Parent | Child | FK column | Required |
|---|---|---|---|
| sales_orders | fulfilments | sales_order_id | Yes |
| warehouses | fulfilments | warehouse_id | Yes |
| users | fulfilments | fulfilled_by | Yes |
| fulfilments | fulfilment_items | fulfilment_id | Yes |
| sales_order_items | fulfilment_items | sales_order_item_id | Yes |
| products | fulfilment_items | product_id | Yes |
| invoices | invoice_items | invoice_id | Yes |
| fulfilment_items | invoice_items | fulfilment_item_id | Yes |
| products | invoice_items | product_id | Yes |
| users | refresh_tokens | user_id | Yes |
| refresh_tokens | refresh_tokens | replaced_by | No |
| users | idempotency_keys | user_id | Yes |
| users | system_settings | updated_by | No |
| fulfilments | delivery_stops | fulfilment_id | No |
| sales_order_items | return_items | sales_order_item_id | Yes |
| users | stock_transfers | dispatched_by / received_by | No |

## 4. Not added (deliberately)

- `stockout_events`: stockout KPI can be derived from `stock_movements` / `stock_balances` for now. Add in V2 if needed.
- `permissions` table: roles are fixed in code (see `03-rbac-matrix.md`), no table needed for the MVP.

## 5. Ledger rules after the delta

- **Receipt:** `stock_movements(+qty, unit_cost)` → `stock_balances.on_hand_qty += qty`, `avg_cost = (old_on_hand*old_avg + qty*unit_cost) / (old_on_hand + qty)`.
- **Confirm order:** `stock_balances.reserved_qty += qty`, `sales_order_items.reserved_qty += qty`.
- **Fulfil:** `stock_movements(-qty, unit_cost = current avg_cost)` → `on_hand -= qty`, `reserved -= qty`; insert `fulfilment_items.unit_cost`; `sales_order_items.fulfilled_qty += qty`. Row lock on `stock_balances`.
- **Invoice:** from `fulfilment_items` where `invoiced_qty < fulfilled_qty`; `sales_order_items.invoiced_qty += qty`.
- **Return (RESTOCKABLE):** `stock_movements(+qty, unit_cost = fulfilment unit_cost)`; `sales_order_items.returned_qty += qty`; credit note at original price.


## Phase 3.0-A additive physical migrations

- V29 adds operational activation, dated assignment history, one current primary per site and eligibility checks. Existing warehouse rows retain their IDs and begin with operations on hold.
- V30 adds versioned receiving plans, line/site allocations, the by-plan receipt balance view, a nullable receipt-to-plan relationship and operation review provenance. The PO lock serializes proposal activation and receipts. Existing posted receipts keep their original links and quantities.
- V31 records the manager entitlement required for disclosure of assistant conversations. Existing conversation history is preserved and initially requires Manager access.
- V32 records return requester provenance and adds views for invoice and return warehouse relationships. Existing origin, fulfilment and invoice data stays in place. Adjustment review and one-time execution use the review records introduced in V30.

Existing physical migration files V1?V28 remain the source for earlier schema. See the Phase 3.0-A handover for deployment and in-flight reconciliation.


V33 stores product dispatch measurement verification, nullable vehicle volume capacity in m3, and nullable successful stop volume in m3. Existing product measurements remain unverified and missing volume stays unknown. Successful dispatch records weight/volume and the compared limits in the existing audit trail.
