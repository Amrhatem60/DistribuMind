CREATE TABLE sales_shipments (
    id uuid PRIMARY KEY,
    sales_order_id uuid NOT NULL REFERENCES sales_orders(id),
    status varchar(20) NOT NULL CHECK (status IN ('PICKED','PACKED','DISPATCHED','DELIVERED','FAILED_HELD','CANCELLED')),
    picked_by uuid NOT NULL REFERENCES users(id),
    picked_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    shortage_reason text,
    pack_assignment_id uuid REFERENCES warehouse_assignments(id),
    packed_at timestamptz,
    delivered_by uuid REFERENCES users(id),
    requested_version bigint,
    CHECK ((pack_assignment_id IS NULL) = (packed_at IS NULL)),
    CHECK ((status = 'DELIVERED') = (delivered_by IS NOT NULL))
);

CREATE INDEX ix_sales_shipment_order ON sales_shipments(sales_order_id,status);

CREATE TABLE sales_shipment_items (
    shipment_id uuid NOT NULL REFERENCES sales_shipments(id),
    sales_order_item_id uuid NOT NULL REFERENCES sales_order_items(id),
    quantity numeric(14,3) NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (shipment_id,sales_order_item_id)
);

ALTER TABLE delivery_stops ADD COLUMN sales_shipment_id uuid REFERENCES sales_shipments(id);
CREATE INDEX ix_delivery_stop_sales_shipment ON delivery_stops(sales_shipment_id);
CREATE UNIQUE INDEX ux_delivery_stop_sales_initial_issue ON delivery_stops(fulfilment_id)
    WHERE sales_shipment_id IS NOT NULL AND fulfilment_id IS NOT NULL;

CREATE TABLE sales_remainder_closures (
    sales_order_id uuid PRIMARY KEY REFERENCES sales_orders(id),
    closed_by uuid NOT NULL REFERENCES users(id),
    closed_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    cancelled_net numeric(14,2) NOT NULL CHECK (cancelled_net >= 0),
    reason text NOT NULL CHECK (btrim(reason) <> '')
);
