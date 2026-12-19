CREATE TABLE notification_dispatches (
    id uuid PRIMARY KEY,
    sender_id uuid NOT NULL REFERENCES users(id),
    title varchar(120) NOT NULL,
    message varchar(1000) NOT NULL,
    priority varchar(12) NOT NULL CHECK (priority IN ('NORMAL','HIGH')),
    recipient_count integer NOT NULL CHECK (recipient_count > 0),
    created_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE notifications
    ADD COLUMN title varchar(120),
    ADD COLUMN priority varchar(12) NOT NULL DEFAULT 'NORMAL' CHECK (priority IN ('NORMAL','HIGH')),
    ADD COLUMN dispatch_id uuid REFERENCES notification_dispatches(id);

CREATE UNIQUE INDEX notification_dispatch_recipient
    ON notifications(dispatch_id, user_id) WHERE dispatch_id IS NOT NULL;

CREATE VIEW inventory_stock_health AS
SELECT p.id AS product_id, p.sku, p.name AS product_name, w.id AS warehouse_id, w.name AS warehouse_name,
       u.code AS unit, b.quantity, b.reserved_qty, b.quantity - b.reserved_qty AS available,
       r.reorder_level,
       CASE WHEN b.id IS NULL THEN 'UNKNOWN'
            WHEN b.quantity = 0 THEN 'OUT_OF_STOCK'
            WHEN b.quantity - b.reserved_qty <= 0 THEN 'FULLY_RESERVED'
            WHEN b.quantity - b.reserved_qty <= r.reorder_level THEN 'LOW_STOCK'
            WHEN r.reorder_level IS NULL THEN 'NO_THRESHOLD'
            ELSE 'SUFFICIENT' END AS status
FROM stock_balances b FULL OUTER JOIN inventory_reorder_levels r USING (product_id, warehouse_id)
JOIN products p ON p.id = COALESCE(b.product_id, r.product_id) AND p.status = 'ACTIVE'
JOIN units u ON u.id = p.unit_id
JOIN warehouses w ON w.id = COALESCE(b.warehouse_id, r.warehouse_id) AND w.active;

CREATE TABLE stock_notification_state (
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    product_id uuid NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    warehouse_id uuid NOT NULL REFERENCES warehouses(id) ON DELETE CASCADE,
    severity varchar(20) NOT NULL,
    PRIMARY KEY (user_id, product_id, warehouse_id)
);
