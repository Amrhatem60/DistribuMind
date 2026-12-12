ALTER TABLE stock_transfers
    ADD COLUMN b2_revision integer CHECK (b2_revision > 0),
    ADD COLUMN release_review_id uuid UNIQUE,
    ADD COLUMN closed_at timestamptz,
    ADD CONSTRAINT ck_transfer_b2_revision_metadata CHECK (
        (b2_revision IS NULL AND release_review_id IS NULL AND closed_at IS NULL)
        OR (b2_revision IS NOT NULL AND release_review_id IS NOT NULL)
    );
ALTER TABLE stock_transfers DROP CONSTRAINT stock_transfers_status_check;
ALTER TABLE stock_transfers ADD CONSTRAINT stock_transfers_status_check CHECK (
    (b2_revision IS NULL AND status IN ('DRAFT','IN_TRANSIT','POSTED','CANCELLED'))
    OR (b2_revision IS NOT NULL AND status IN ('DRAFT','RESERVED','RELEASED','IN_TRANSIT','RECEIVED','CLOSED','CANCELLED')
        AND (status='CLOSED')=(closed_at IS NOT NULL))
);

CREATE TABLE transfer_custody (
    line_id uuid PRIMARY KEY REFERENCES stock_transfer_items(id),
    revision integer NOT NULL CHECK (revision>0),
    reserved_quantity numeric(16,3) NOT NULL DEFAULT 0 CHECK (reserved_quantity>=0),
    dispatch_operation_id uuid UNIQUE REFERENCES inventory_operations(id),
    shipped_quantity numeric(16,3),
    shipped_value numeric(34,6),
    remaining_quantity numeric(16,3),
    remaining_value numeric(34,6),
    CHECK ((dispatch_operation_id IS NULL AND shipped_quantity IS NULL AND shipped_value IS NULL
            AND remaining_quantity IS NULL AND remaining_value IS NULL)
        OR (dispatch_operation_id IS NOT NULL AND reserved_quantity=0
            AND shipped_quantity IS NOT NULL AND shipped_quantity>0
            AND shipped_value IS NOT NULL AND shipped_value>=0
            AND remaining_quantity IS NOT NULL AND remaining_quantity BETWEEN 0 AND shipped_quantity
            AND remaining_value IS NOT NULL AND remaining_value BETWEEN 0 AND shipped_value
            AND (remaining_quantity<>0 OR remaining_value=0)))
);

CREATE TABLE transfer_events (
    id uuid PRIMARY KEY,
    transfer_id uuid NOT NULL REFERENCES stock_transfers(id),
    revision integer NOT NULL CHECK (revision>0),
    kind varchar(30) NOT NULL CHECK (kind IN ('REVISE','RESERVE','RELEASE','DISPATCH','RECEIVE','INVESTIGATE',
        'PROPOSE','CONFIRM_SOURCE','CONFIRM_DESTINATION','APPROVE_LOSS','RESOLVE','CLOSE','CANCEL')),
    actor_id uuid NOT NULL REFERENCES users(id),
    case_id uuid,
    payload jsonb NOT NULL,
    recorded_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX ix_transfer_events_transfer ON transfer_events(transfer_id, recorded_at, id);
CREATE UNIQUE INDEX ux_transfer_one_dispatch ON transfer_events(transfer_id) WHERE kind='DISPATCH';
CREATE UNIQUE INDEX ux_transfer_case_action ON transfer_events(case_id,kind)
    WHERE kind IN ('PROPOSE','CONFIRM_SOURCE','CONFIRM_DESTINATION','APPROVE_LOSS','RESOLVE');

CREATE TABLE transfer_event_lines (
    event_id uuid NOT NULL REFERENCES transfer_events(id),
    line_id uuid NOT NULL REFERENCES stock_transfer_items(id),
    quantity numeric(16,3) NOT NULL CHECK (quantity>0),
    value numeric(34,6) NOT NULL CHECK (value>=0),
    operation_id uuid UNIQUE REFERENCES inventory_operations(id),
    PRIMARY KEY(event_id,line_id)
);
CREATE TABLE transfer_discrepancies (
    id uuid PRIMARY KEY,
    event_id uuid NOT NULL REFERENCES transfer_events(id),
    line_id uuid NOT NULL REFERENCES stock_transfer_items(id),
    kind varchar(20) NOT NULL CHECK (kind IN ('SHORT','DAMAGED','REJECTED','MISSING','UNKNOWN_CUSTODY')),
    quantity numeric(16,3) NOT NULL CHECK (quantity>0),
    value numeric(34,6) NOT NULL CHECK (value>=0),
    location varchar(240) NOT NULL CHECK (length(trim(location))>0),
    evidence varchar(500) NOT NULL CHECK (length(trim(evidence))>0)
);
ALTER TABLE transfer_events ADD CONSTRAINT fk_transfer_event_case
    FOREIGN KEY(case_id) REFERENCES transfer_discrepancies(id);
CREATE INDEX ix_transfer_discrepancy_line ON transfer_discrepancies(line_id);

CREATE TRIGGER transfer_events_immutable BEFORE UPDATE OR DELETE ON transfer_events
    FOR EACH ROW EXECUTE FUNCTION inventory_posted_records_are_immutable();
CREATE TRIGGER transfer_event_lines_immutable BEFORE UPDATE OR DELETE ON transfer_event_lines
    FOR EACH ROW EXECUTE FUNCTION inventory_posted_records_are_immutable();
CREATE TRIGGER transfer_discrepancies_immutable BEFORE UPDATE OR DELETE ON transfer_discrepancies
    FOR EACH ROW EXECUTE FUNCTION inventory_posted_records_are_immutable();
CREATE TRIGGER transfer_events_no_truncate BEFORE TRUNCATE ON transfer_events
    FOR EACH STATEMENT EXECUTE FUNCTION inventory_posted_records_are_immutable();
CREATE TRIGGER transfer_event_lines_no_truncate BEFORE TRUNCATE ON transfer_event_lines
    FOR EACH STATEMENT EXECUTE FUNCTION inventory_posted_records_are_immutable();
CREATE TRIGGER transfer_discrepancies_no_truncate BEFORE TRUNCATE ON transfer_discrepancies
    FOR EACH STATEMENT EXECUTE FUNCTION inventory_posted_records_are_immutable();

CREATE FUNCTION guard_stock_transfer_transition() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.b2_revision IS NULL THEN
        IF NEW.b2_revision IS NOT NULL THEN RAISE EXCEPTION 'Legacy transfer provenance cannot be invented'; END IF;
        RETURN NEW;
    END IF;
    IF NEW.b2_revision IS NULL OR NEW.b2_revision NOT BETWEEN OLD.b2_revision AND OLD.b2_revision+1
       OR (NEW.b2_revision<>OLD.b2_revision AND
          (OLD.status NOT IN ('DRAFT','RESERVED','RELEASED') OR NEW.status<>'DRAFT'
           OR NEW.release_review_id=OLD.release_review_id))
       OR (NEW.b2_revision=OLD.b2_revision AND NEW.release_review_id<>OLD.release_review_id)
       OR NEW.source_warehouse_id<>OLD.source_warehouse_id OR NEW.destination_warehouse_id<>OLD.destination_warehouse_id
       OR NOT (NEW.status=OLD.status
          OR (OLD.status='DRAFT' AND NEW.status IN ('RESERVED','CANCELLED'))
          OR (OLD.status='RESERVED' AND NEW.status IN ('DRAFT','RELEASED','CANCELLED'))
          OR (OLD.status='RELEASED' AND NEW.status IN ('DRAFT','IN_TRANSIT','CANCELLED'))
          OR (OLD.status='IN_TRANSIT' AND NEW.status='RECEIVED')
          OR (OLD.status='RECEIVED' AND NEW.status='CLOSED')) THEN
        RAISE EXCEPTION 'Invalid transfer transition' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END
$$;
CREATE TRIGGER stock_transfer_transitions BEFORE UPDATE ON stock_transfers
    FOR EACH ROW EXECUTE FUNCTION guard_stock_transfer_transition();

CREATE FUNCTION transfer_custody_reconciles(p_transfer uuid) RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT EXISTS (SELECT FROM stock_transfer_items WHERE transfer_id=p_transfer)
        AND NOT EXISTS (
            SELECT FROM stock_transfer_items i LEFT JOIN transfer_custody c ON c.line_id=i.id
            LEFT JOIN LATERAL (
                SELECT sum(l.quantity) quantity,sum(l.value) value
                FROM transfer_event_lines l JOIN transfer_events e ON e.id=l.event_id
                WHERE l.line_id=i.id AND e.transfer_id=p_transfer AND e.kind IN ('RECEIVE','RESOLVE')
            ) disposed ON true
            WHERE i.transfer_id=p_transfer AND
                (c.dispatch_operation_id IS NULL OR c.remaining_quantity<>0 OR c.remaining_value<>0
                OR c.shipped_quantity IS DISTINCT FROM i.quantity
                OR c.shipped_quantity IS DISTINCT FROM disposed.quantity
                OR c.shipped_value IS DISTINCT FROM disposed.value))
        AND NOT EXISTS (
            SELECT FROM transfer_discrepancies d JOIN stock_transfer_items i ON i.id=d.line_id
            WHERE i.transfer_id=p_transfer AND NOT EXISTS (
                SELECT FROM transfer_events r JOIN transfer_event_lines l ON l.event_id=r.id AND l.line_id=i.id
                WHERE r.kind='RESOLVE' AND r.case_id=d.id AND r.transfer_id=p_transfer
                    AND l.quantity=d.quantity AND l.value=d.value));
$$;

CREATE FUNCTION guard_transfer_custody_commit() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.b2_revision IS NULL OR NEW.status=OLD.status THEN RETURN NULL; END IF;
    IF NEW.status IN ('RESERVED','RELEASED') AND EXISTS (
        SELECT FROM stock_transfer_items i LEFT JOIN transfer_custody c ON c.line_id=i.id
        WHERE i.transfer_id=NEW.id AND (c.revision IS DISTINCT FROM NEW.b2_revision
            OR c.reserved_quantity IS DISTINCT FROM i.quantity OR c.dispatch_operation_id IS NOT NULL)
    ) THEN RAISE EXCEPTION 'Transfer requires matching stock reservations'; END IF;
    IF NEW.status IN ('IN_TRANSIT','RECEIVED','CLOSED') AND NOT EXISTS (
        SELECT FROM transfer_events e WHERE e.transfer_id=NEW.id AND e.kind='DISPATCH'
            AND length(trim(e.payload->>'evidence'))>0 AND length(trim(e.payload->>'custodian'))>0
    ) THEN RAISE EXCEPTION 'Transfer requires verifiable dispatch evidence'; END IF;
    IF NEW.status IN ('RECEIVED','CLOSED') AND NOT transfer_custody_reconciles(NEW.id)
    THEN RAISE EXCEPTION 'Transfer quantity or carrying value is not reconciled'; END IF;
    RETURN NULL;
END
$$;
CREATE CONSTRAINT TRIGGER stock_transfer_requires_custody AFTER UPDATE ON stock_transfers
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION guard_transfer_custody_commit();

CREATE FUNCTION verify_transfer_dispatch_carrying_value() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.dispatch_operation_id IS NOT NULL AND NOT EXISTS (
        SELECT FROM inventory_operations o JOIN stock_transfer_items i ON i.id=NEW.line_id
        JOIN stock_transfers t ON t.id=i.transfer_id
        WHERE o.id=NEW.dispatch_operation_id AND o.source_type='STOCK_TRANSFER' AND o.source_id=t.id
            AND o.source_line_id=i.id AND o.event='TRANSFER_OUT' AND o.product_id=i.product_id
            AND o.warehouse_id=t.source_warehouse_id AND -o.quantity_delta=NEW.shipped_quantity
            AND -o.carrying_value_delta=NEW.shipped_value
    ) THEN RAISE EXCEPTION 'Transit value must match the exact source posting'; END IF;
    IF TG_OP='UPDATE' AND OLD.dispatch_operation_id IS NOT NULL AND (
        OLD.dispatch_operation_id IS DISTINCT FROM NEW.dispatch_operation_id
        OR OLD.shipped_quantity IS DISTINCT FROM NEW.shipped_quantity
        OR OLD.shipped_value IS DISTINCT FROM NEW.shipped_value OR OLD.revision<>NEW.revision
        OR NEW.remaining_quantity>OLD.remaining_quantity OR NEW.remaining_value>OLD.remaining_value
    ) THEN RAISE EXCEPTION 'Posted dispatch evidence is immutable'; END IF;
    RETURN NEW;
END
$$;
CREATE TRIGGER transfer_custody_matches_dispatch BEFORE INSERT OR UPDATE ON transfer_custody
    FOR EACH ROW EXECUTE FUNCTION verify_transfer_dispatch_carrying_value();
