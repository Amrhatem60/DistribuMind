CREATE TABLE purchase_orders (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  po_number varchar(40) NOT NULL UNIQUE,
  supplier_id uuid NOT NULL REFERENCES suppliers(id),
  order_date date NOT NULL,
  expected_delivery_date date,
  notes varchar(1000),
  status varchar(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','SUBMITTED','APPROVED','CANCELLED')),
  subtotal numeric(16,2) NOT NULL DEFAULT 0 CHECK (subtotal >= 0),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT ck_po_delivery_date CHECK (expected_delivery_date IS NULL OR expected_delivery_date >= order_date)
);
CREATE INDEX ix_purchase_orders_supplier ON purchase_orders(supplier_id);
CREATE INDEX ix_purchase_orders_status ON purchase_orders(status);

CREATE TABLE purchase_order_items (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  purchase_order_id uuid NOT NULL REFERENCES purchase_orders(id) ON DELETE CASCADE,
  product_id uuid NOT NULL REFERENCES products(id),
  quantity numeric(16,3) NOT NULL CHECK (quantity > 0),
  unit_cost numeric(16,4) NOT NULL CHECK (unit_cost >= 0),
  line_total numeric(16,2) NOT NULL CHECK (line_total >= 0)
);
CREATE INDEX ix_po_items_product ON purchase_order_items(product_id);
