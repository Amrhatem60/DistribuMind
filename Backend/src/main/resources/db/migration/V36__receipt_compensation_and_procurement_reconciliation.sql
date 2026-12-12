ALTER TABLE stock_movements DROP CONSTRAINT stock_movements_movement_type_check;
ALTER TABLE stock_movements ADD CONSTRAINT stock_movements_movement_type_check CHECK (
    movement_type IN ('GOODS_RECEIPT','RECEIPT_CORRECTION','ADJUSTMENT_IN','ADJUSTMENT_OUT',
                      'TRANSFER_IN','TRANSFER_OUT','RETURN_IN','ISSUE_OUT'));

CREATE TABLE receipt_corrections (
    id uuid PRIMARY KEY,
    receipt_item_id uuid NOT NULL REFERENCES goods_receipt_items(id),
    requester_id uuid NOT NULL REFERENCES users(id),
    requester_assignment_id uuid NOT NULL REFERENCES warehouse_assignments(id),
    source_unit_id uuid NOT NULL REFERENCES units(id),
    finance_reviewer_id uuid NOT NULL REFERENCES users(id),
    revision integer NOT NULL CHECK (revision > 0),
    state varchar(20) NOT NULL CHECK (state IN ('SUBMITTED','SITE_VERIFIED','FINANCE_HOLD','APPROVED',
        'POSTED','REJECTED','ESCALATED')),
    accepted_delta numeric(16,3) NOT NULL CHECK (accepted_delta >= 0),
    rejected_delta numeric(16,3) NOT NULL CHECK (rejected_delta >= 0),
    reason varchar(500) NOT NULL CHECK (btrim(reason) <> ''),
    source_reference varchar(240) NOT NULL CHECK (btrim(source_reference) <> ''),
    site_reviewer_id uuid REFERENCES users(id),
    site_assignment_id uuid REFERENCES warehouse_assignments(id),
    hold_reason varchar(120),
    CHECK (accepted_delta > 0 OR rejected_delta > 0),
    CHECK (finance_reviewer_id <> requester_id),
    CHECK (site_reviewer_id IS NULL OR site_reviewer_id NOT IN (requester_id, finance_reviewer_id)),
    CHECK ((site_reviewer_id IS NULL) = (site_assignment_id IS NULL))
);
CREATE INDEX ix_receipt_corrections_line ON receipt_corrections(receipt_item_id);
CREATE INDEX ix_receipt_corrections_finance ON receipt_corrections(finance_reviewer_id, state);

CREATE TABLE receipt_correction_events (
    id uuid PRIMARY KEY,
    correction_id uuid NOT NULL REFERENCES receipt_corrections(id),
    revision integer NOT NULL CHECK (revision > 0),
    action varchar(24) NOT NULL,
    state varchar(20) NOT NULL,
    actor_id uuid NOT NULL REFERENCES users(id),
    payload jsonb NOT NULL,
    recorded_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX ix_receipt_correction_history ON receipt_correction_events(correction_id, recorded_at);

CREATE TABLE receipt_compensations (
    correction_id uuid PRIMARY KEY REFERENCES receipt_corrections(id),
    revision integer NOT NULL CHECK (revision > 0),
    receipt_item_id uuid NOT NULL REFERENCES goods_receipt_items(id),
    plan_id uuid REFERENCES receiving_plans(id),
    accepted_quantity numeric(16,3) NOT NULL CHECK (accepted_quantity >= 0),
    rejected_quantity numeric(16,3) NOT NULL CHECK (rejected_quantity >= 0),
    inventory_operation_id uuid UNIQUE REFERENCES inventory_operations(id),
    posted_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK (accepted_quantity > 0 OR rejected_quantity > 0),
    CHECK ((accepted_quantity > 0) = (inventory_operation_id IS NOT NULL))
);
CREATE INDEX ix_receipt_compensation_line ON receipt_compensations(receipt_item_id);

CREATE TABLE receipt_rejected_custody (
    receipt_item_id uuid PRIMARY KEY REFERENCES goods_receipt_items(id),
    quantity numeric(16,3) NOT NULL CHECK (quantity > 0),
    location varchar(240) NOT NULL CHECK (btrim(location) <> ''),
    custodian_id uuid NOT NULL REFERENCES users(id),
    evidence varchar(500) NOT NULL CHECK (btrim(evidence) <> '')
);
CREATE TABLE receipt_rejection_dispositions (
    id uuid PRIMARY KEY,
    receipt_item_id uuid NOT NULL REFERENCES receipt_rejected_custody(receipt_item_id),
    quantity numeric(16,3) NOT NULL CHECK (quantity > 0),
    reviewer_id uuid NOT NULL REFERENCES users(id),
    evidence varchar(500) NOT NULL CHECK (btrim(evidence) <> ''),
    recorded_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX ix_receipt_dispositions_line ON receipt_rejection_dispositions(receipt_item_id);

CREATE VIEW procurement_line_receipt_totals AS
SELECT i.purchase_order_item_id AS line_id, g.warehouse_id,
       sum(i.received_quantity) AS gross_physical, sum(i.accepted_quantity) AS gross_accepted,
       sum(i.received_quantity - i.accepted_quantity) AS gross_rejected,
       sum(coalesce(c.accepted,0)) AS compensated_accepted, sum(coalesce(c.rejected,0)) AS compensated_rejected
FROM goods_receipt_items i JOIN goods_receipts g ON g.id=i.goods_receipt_id
LEFT JOIN (SELECT receipt_item_id, sum(accepted_quantity) AS accepted, sum(rejected_quantity) AS rejected
           FROM receipt_compensations GROUP BY receipt_item_id) c ON c.receipt_item_id=i.id
WHERE g.status='POSTED'
GROUP BY i.purchase_order_item_id, g.warehouse_id;

CREATE TABLE procurement_reconciliation_plans (
    plan_id uuid PRIMARY KEY REFERENCES receiving_plans(id),
    prior_status varchar(20) NOT NULL,
    action varchar(12) NOT NULL CHECK (action IN ('REALLOCATE','CLOSE')),
    commitment_evidence varchar(500) NOT NULL CHECK (btrim(commitment_evidence) <> ''),
    receipt_snapshot jsonb NOT NULL
);

CREATE TABLE procurement_replacement_links (
    replacement_line_id uuid PRIMARY KEY REFERENCES purchase_order_items(id),
    original_line_id uuid NOT NULL REFERENCES purchase_order_items(id),
    rejected_receipt_item_id uuid REFERENCES goods_receipt_items(id),
    arrangement varchar(12) NOT NULL CHECK (arrangement IN ('FREE','PAID')),
    quantity numeric(16,3) NOT NULL CHECK (quantity > 0),
    requester_id uuid NOT NULL REFERENCES users(id),
    commercial_evidence varchar(500) NOT NULL CHECK (btrim(commercial_evidence) <> ''),
    cost_evidence varchar(500),
    approved_unit_cost numeric(16,4) CHECK (approved_unit_cost>=0),
    finance_reviewer_id uuid NOT NULL REFERENCES users(id),
    finance_reviewed_at timestamptz,
    CHECK (replacement_line_id<>original_line_id AND finance_reviewer_id<>requester_id),
    CHECK ((finance_reviewed_at IS NULL)=(cost_evidence IS NULL)),
    CHECK ((finance_reviewed_at IS NULL)=(approved_unit_cost IS NULL))
);
CREATE INDEX ix_procurement_replacement_source ON procurement_replacement_links(original_line_id,rejected_receipt_item_id);

CREATE TRIGGER receipt_correction_events_immutable BEFORE UPDATE OR DELETE OR TRUNCATE ON receipt_correction_events
    FOR EACH STATEMENT EXECUTE FUNCTION inventory_posted_records_are_immutable();
CREATE TRIGGER receipt_compensations_immutable BEFORE UPDATE OR DELETE OR TRUNCATE ON receipt_compensations
    FOR EACH STATEMENT EXECUTE FUNCTION inventory_posted_records_are_immutable();
CREATE TRIGGER receipt_rejected_custody_immutable BEFORE UPDATE OR DELETE OR TRUNCATE ON receipt_rejected_custody
    FOR EACH STATEMENT EXECUTE FUNCTION inventory_posted_records_are_immutable();
CREATE TRIGGER receipt_rejection_dispositions_immutable BEFORE UPDATE OR DELETE OR TRUNCATE ON receipt_rejection_dispositions
    FOR EACH STATEMENT EXECUTE FUNCTION inventory_posted_records_are_immutable();

ALTER TABLE goods_receipt_items ADD COLUMN rejection_location varchar(240),
    ADD COLUMN rejection_evidence varchar(500), ADD COLUMN received_unit_id uuid REFERENCES units(id);

CREATE TRIGGER procurement_reconciliation_plans_immutable BEFORE UPDATE OR DELETE OR TRUNCATE ON procurement_reconciliation_plans
    FOR EACH STATEMENT EXECUTE FUNCTION inventory_posted_records_are_immutable();
