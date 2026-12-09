ALTER TABLE purchase_orders ADD COLUMN prepared_by uuid REFERENCES users(id);

CREATE TABLE operation_reviews (
    operation varchar(40) NOT NULL,
    record_id uuid NOT NULL,
    requester uuid NOT NULL REFERENCES users(id),
    requester_role varchar(30) NOT NULL REFERENCES roles(name),
    assignment_id uuid REFERENCES warehouse_assignments(id),
    payload jsonb NOT NULL,
    requested_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    approved_by uuid REFERENCES users(id),
    approved_at timestamptz,
    PRIMARY KEY (operation,record_id),
    CHECK ((approved_by IS NULL) = (approved_at IS NULL)),
    CHECK (approved_by IS NULL OR approved_by <> requester)
);

CREATE TABLE receiving_plans (
    id uuid PRIMARY KEY,
    purchase_order_id uuid NOT NULL REFERENCES purchase_orders(id),
    default_warehouse_id uuid REFERENCES warehouses(id),
    reason varchar(500) NOT NULL CHECK (btrim(reason) <> ''),
    state varchar(12) NOT NULL CHECK (state IN ('PROPOSED','ACTIVE','SUPERSEDED')),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE UNIQUE INDEX ux_receiving_plan_current ON receiving_plans(purchase_order_id,state)
    WHERE state IN ('PROPOSED','ACTIVE');
CREATE TABLE receiving_allocations (
    plan_id uuid NOT NULL REFERENCES receiving_plans(id),
    order_item_id uuid NOT NULL REFERENCES purchase_order_items(id),
    warehouse_id uuid NOT NULL REFERENCES warehouses(id),
    quantity numeric(16,3) NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (plan_id, order_item_id, warehouse_id)
);
CREATE INDEX ix_receiving_site ON receiving_allocations(warehouse_id,plan_id);
ALTER TABLE goods_receipts ADD COLUMN receiving_plan_id uuid REFERENCES receiving_plans(id);
CREATE VIEW receiving_allocation_balances AS
SELECT a.*, a.quantity - COALESCE((
    SELECT sum(i.received_quantity) FROM goods_receipt_items i JOIN goods_receipts g ON g.id=i.goods_receipt_id
    WHERE i.purchase_order_item_id=a.order_item_id AND g.warehouse_id=a.warehouse_id
      AND g.receiving_plan_id=a.plan_id AND g.status='POSTED'
),0) AS remaining
FROM receiving_allocations a;
