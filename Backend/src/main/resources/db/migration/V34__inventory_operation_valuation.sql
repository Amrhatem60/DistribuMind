ALTER TABLE stock_balances
    ADD COLUMN valuation_state varchar(20) NOT NULL DEFAULT 'PENDING_OPENING',
    ADD COLUMN known_value numeric(34,6),
    ADD COLUMN valuation_cutoff timestamptz,
    ADD CONSTRAINT ck_stock_valuation_state CHECK (
        (valuation_state = 'PENDING_OPENING' AND known_value IS NULL AND valuation_cutoff IS NULL)
        OR (valuation_state = 'EMPTY' AND quantity = 0 AND known_value IS NOT NULL AND known_value = 0)
        OR (valuation_state IN ('KNOWN', 'INCOMPLETE') AND quantity > 0 AND known_value IS NOT NULL AND known_value >= 0)
    );

CREATE TABLE inventory_operations (
    id uuid PRIMARY KEY,
    source_type varchar(40) NOT NULL,
    source_id uuid NOT NULL,
    source_line_id uuid NOT NULL,
    event varchar(30) NOT NULL,
    product_id uuid NOT NULL REFERENCES products(id),
    warehouse_id uuid NOT NULL REFERENCES warehouses(id),
    quantity_delta numeric(16,3) NOT NULL,
    reservation_delta numeric(16,3) NOT NULL DEFAULT 0,
    carrying_value_delta numeric(34,6),
    unit_cost numeric(22,6),
    currency char(3) NOT NULL DEFAULT 'EGP' CHECK (currency = 'EGP'),
    cost_provenance varchar(30) NOT NULL,
    valuation_state varchar(20) NOT NULL CHECK (valuation_state IN ('EMPTY','KNOWN','INCOMPLETE','PENDING_OPENING')),
    payload_hash char(64) NOT NULL,
    recorded_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    effective_at timestamptz NOT NULL DEFAULT transaction_timestamp(),
    requester_id uuid REFERENCES users(id),
    reviewer_id uuid REFERENCES users(id),
    reason varchar(500),
    source_revision varchar(120),
    compensates_id uuid REFERENCES inventory_operations(id),
    UNIQUE (source_type, source_id, source_line_id, event),
    CHECK (requester_id IS NULL OR reviewer_id IS NULL OR requester_id <> reviewer_id),
    CHECK (effective_at <= recorded_at),
    CHECK (unit_cost IS NULL OR unit_cost >= 0),
    CHECK (
        (event = 'OPENING' AND quantity_delta = 0 AND reservation_delta = 0 AND reviewer_id IS NOT NULL)
        OR (event IN ('RESERVE','RELEASE') AND quantity_delta = 0 AND reservation_delta <> 0 AND carrying_value_delta IS NULL)
        OR (event NOT IN ('OPENING','RESERVE','RELEASE') AND quantity_delta <> 0 AND reservation_delta = 0
            AND (carrying_value_delta IS NULL OR carrying_value_delta * sign(quantity_delta) >= 0))
    )
);
CREATE INDEX ix_inventory_operations_pool ON inventory_operations(warehouse_id, product_id, recorded_at);
CREATE UNIQUE INDEX ux_inventory_operations_opening
    ON inventory_operations(warehouse_id, product_id) WHERE event = 'OPENING';

ALTER TABLE stock_movements ADD COLUMN operation_id uuid UNIQUE REFERENCES inventory_operations(id);
ALTER TABLE fulfilment_items ADD COLUMN inventory_operation_id uuid UNIQUE REFERENCES inventory_operations(id);
ALTER TABLE fulfilments
    ADD COLUMN source_version bigint,
    ADD COLUMN requested_version bigint;
CREATE UNIQUE INDEX ux_fulfilment_source_version ON fulfilments(sales_order_id, source_version)
    WHERE source_version IS NOT NULL;

CREATE FUNCTION inventory_posted_records_are_immutable() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Posted inventory records are immutable' USING ERRCODE = '55000';
END
$$;

CREATE TRIGGER inventory_operations_immutable BEFORE UPDATE OR DELETE ON inventory_operations
    FOR EACH ROW EXECUTE FUNCTION inventory_posted_records_are_immutable();
CREATE TRIGGER inventory_operations_no_truncate BEFORE TRUNCATE ON inventory_operations
    FOR EACH STATEMENT EXECUTE FUNCTION inventory_posted_records_are_immutable();
CREATE TRIGGER stock_movements_immutable BEFORE UPDATE OR DELETE ON stock_movements
    FOR EACH ROW EXECUTE FUNCTION inventory_posted_records_are_immutable();
CREATE TRIGGER stock_movements_no_truncate BEFORE TRUNCATE ON stock_movements
    FOR EACH STATEMENT EXECUTE FUNCTION inventory_posted_records_are_immutable();

CREATE FUNCTION inventory_verify_movement_operation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT FROM inventory_operations o
        WHERE o.id = NEW.operation_id AND o.product_id = NEW.product_id AND o.warehouse_id = NEW.warehouse_id
          AND o.quantity_delta = NEW.quantity_delta AND o.event = NEW.movement_type
          AND o.source_type = NEW.reference_type AND o.source_id = NEW.reference_id
    ) THEN
        RAISE EXCEPTION 'Stock movement requires its matching inventory operation' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER stock_movements_require_operation BEFORE INSERT ON stock_movements
    FOR EACH ROW EXECUTE FUNCTION inventory_verify_movement_operation();

CREATE FUNCTION inventory_require_posted_movement() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.quantity_delta <> 0 AND NOT EXISTS (SELECT FROM stock_movements WHERE operation_id = NEW.id) THEN
        RAISE EXCEPTION 'Inventory operation requires its stock movement' USING ERRCODE = '23514';
    END IF;
    RETURN NULL;
END
$$;

CREATE CONSTRAINT TRIGGER inventory_operation_requires_movement AFTER INSERT ON inventory_operations
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION inventory_require_posted_movement();
