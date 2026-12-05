CREATE TABLE stock_movements (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    warehouse_id UUID NOT NULL REFERENCES warehouses(id) ON DELETE RESTRICT,
    movement_type VARCHAR(30) NOT NULL CHECK (movement_type IN ('GOODS_RECEIPT','ADJUSTMENT_IN','ADJUSTMENT_OUT','TRANSFER_IN','TRANSFER_OUT','RETURN_IN','ISSUE_OUT')),
    quantity_delta NUMERIC(16,3) NOT NULL CHECK (quantity_delta <> 0),
    reference_type VARCHAR(40) NOT NULL,
    reference_id UUID,
    reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by UUID
);
CREATE INDEX ix_stock_movements_product_warehouse_date ON stock_movements(product_id, warehouse_id, created_at DESC);
CREATE INDEX ix_stock_movements_reference ON stock_movements(reference_type, reference_id);
CREATE INDEX ix_stock_movements_warehouse_date ON stock_movements(warehouse_id, created_at DESC);
-- Goods receipt posting is guarded by a row lock and a DRAFT -> POSTED transition.
