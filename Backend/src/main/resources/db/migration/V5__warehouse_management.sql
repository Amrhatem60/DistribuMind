CREATE TABLE warehouses (
    id UUID PRIMARY KEY,
    code VARCHAR(30) NOT NULL,
    name VARCHAR(120) NOT NULL,
    address VARCHAR(250) NOT NULL,
    city VARCHAR(100),
    description VARCHAR(1000),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_warehouses_code UNIQUE (code)
);
CREATE INDEX ix_warehouses_active ON warehouses(active);

-- Inventory balance projection is introduced now so warehouse deactivation
-- can enforce the documented no-stock rule. Stock Ledger owns its updates.
CREATE TABLE stock_balances (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    warehouse_id UUID NOT NULL REFERENCES warehouses(id) ON DELETE RESTRICT,
    quantity NUMERIC(16,3) NOT NULL DEFAULT 0,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_stock_balance_product_warehouse UNIQUE (product_id, warehouse_id),
    CONSTRAINT ck_stock_balance_quantity_nonnegative CHECK (quantity >= 0)
);
CREATE INDEX ix_stock_balances_warehouse ON stock_balances(warehouse_id);
CREATE INDEX ix_stock_balances_product ON stock_balances(product_id);
CREATE UNIQUE INDEX ux_warehouses_code_ci ON warehouses (LOWER(code));
ALTER TABLE goods_receipts
    ADD CONSTRAINT fk_goods_receipts_warehouse
    FOREIGN KEY (warehouse_id) REFERENCES warehouses(id) ON DELETE RESTRICT;
