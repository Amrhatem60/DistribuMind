CREATE TABLE inventory_reorder_levels (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    warehouse_id UUID NOT NULL REFERENCES warehouses(id) ON DELETE RESTRICT,
    reorder_level NUMERIC(16,3) NOT NULL CHECK (reorder_level >= 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_inventory_reorder_product_warehouse UNIQUE (product_id, warehouse_id)
);
CREATE INDEX ix_inventory_reorder_warehouse ON inventory_reorder_levels(warehouse_id);
