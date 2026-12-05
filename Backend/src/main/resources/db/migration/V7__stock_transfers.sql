CREATE TABLE stock_transfers (
    id UUID PRIMARY KEY,
    source_warehouse_id UUID NOT NULL REFERENCES warehouses(id) ON DELETE RESTRICT,
    destination_warehouse_id UUID NOT NULL REFERENCES warehouses(id) ON DELETE RESTRICT,
    status VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT','POSTED','CANCELLED')),
    notes VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    posted_at TIMESTAMPTZ,
    CONSTRAINT ck_stock_transfer_different_warehouses CHECK (source_warehouse_id <> destination_warehouse_id)
);
CREATE INDEX ix_stock_transfers_status_created ON stock_transfers(status, created_at DESC);

CREATE TABLE stock_transfer_items (
    id UUID PRIMARY KEY,
    transfer_id UUID NOT NULL REFERENCES stock_transfers(id) ON DELETE CASCADE,
    product_id UUID NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    quantity NUMERIC(16,3) NOT NULL CHECK (quantity > 0),
    CONSTRAINT uq_stock_transfer_product UNIQUE (transfer_id, product_id)
);
CREATE INDEX ix_stock_transfer_items_product ON stock_transfer_items(product_id);
