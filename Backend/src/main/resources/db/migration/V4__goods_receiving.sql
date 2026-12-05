CREATE TABLE goods_receipts (
    id UUID PRIMARY KEY,
    receipt_number VARCHAR(40) NOT NULL UNIQUE,
    purchase_order_id UUID NOT NULL REFERENCES purchase_orders(id),
    received_date DATE NOT NULL,
    warehouse_id UUID NOT NULL,
    notes VARCHAR(1000),
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_goods_receipts_po ON goods_receipts(purchase_order_id);
CREATE INDEX ix_goods_receipts_status ON goods_receipts(status);

CREATE TABLE goods_receipt_items (
    id UUID PRIMARY KEY,
    goods_receipt_id UUID NOT NULL REFERENCES goods_receipts(id) ON DELETE CASCADE,
    purchase_order_item_id UUID NOT NULL REFERENCES purchase_order_items(id),
    received_quantity NUMERIC(16,3) NOT NULL CHECK (received_quantity > 0),
    CONSTRAINT uq_receipt_po_item UNIQUE (goods_receipt_id, purchase_order_item_id)
);
CREATE INDEX ix_goods_receipt_items_po_item ON goods_receipt_items(purchase_order_item_id);
