CREATE TABLE sales_customer_credits (
    credit_note_id uuid PRIMARY KEY REFERENCES credit_notes(id)
);

CREATE TABLE sales_ar_settlements (
    id uuid PRIMARY KEY,
    invoice_id uuid NOT NULL REFERENCES invoices(id),
    payment_id uuid REFERENCES payments(id),
    credit_note_id uuid REFERENCES sales_customer_credits(credit_note_id),
    prepaid_order_id uuid REFERENCES sales_commercial_commitments(sales_order_id),
    amount_delta numeric(14,2) NOT NULL CHECK (amount_delta <> 0),
    reverses uuid UNIQUE,
    posted_by uuid NOT NULL REFERENCES users(id),
    posted_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    CHECK ((payment_id IS NULL) <> (credit_note_id IS NULL)),
    CHECK ((amount_delta < 0) = (reverses IS NOT NULL)),
    CHECK (prepaid_order_id IS NULL OR (payment_id IS NOT NULL AND reverses IS NULL))
);

CREATE INDEX ix_sales_ar_settlement_invoice ON sales_ar_settlements(invoice_id);
CREATE INDEX ix_sales_ar_settlement_payment ON sales_ar_settlements(payment_id);
CREATE INDEX ix_sales_ar_settlement_credit ON sales_ar_settlements(credit_note_id);
CREATE INDEX ix_sales_ar_settlement_prepaid_order ON sales_ar_settlements(prepaid_order_id);

CREATE VIEW sales_ar_payment_totals AS
    SELECT id,payment_id,invoice_id,allocated_amount, NULL::uuid AS prepaid_order_id
    FROM payment_allocations
    UNION ALL
    SELECT id,payment_id,invoice_id,amount_delta,prepaid_order_id
    FROM sales_ar_settlements WHERE payment_id IS NOT NULL;

CREATE VIEW sales_ar_credit_totals AS
    SELECT note.id AS credit_note_id,note.invoice_id,note.amount AS applied
    FROM credit_notes note
    WHERE note.status='APPROVED' AND NOT EXISTS (
        SELECT 1 FROM sales_customer_credits managed WHERE managed.credit_note_id=note.id)
    UNION ALL
    SELECT credit_note_id,invoice_id,amount_delta
    FROM sales_ar_settlements WHERE credit_note_id IS NOT NULL;

CREATE TABLE sales_ar_corrections (
    id uuid PRIMARY KEY,
    customer_id uuid NOT NULL REFERENCES customers(id),
    invoice_id uuid NOT NULL REFERENCES invoices(id),
    payment_allocation_id uuid,
    observed_version bigint NOT NULL CHECK (observed_version >= 0),
    reason text NOT NULL CHECK (btrim(reason) <> ''),
    applied_at timestamptz
);

CREATE INDEX ix_sales_ar_correction_invoice ON sales_ar_corrections(invoice_id);

ALTER TABLE returns ADD COLUMN inspected_by uuid REFERENCES users(id);

CREATE TABLE sales_return_custody (
    return_item_id uuid PRIMARY KEY REFERENCES return_items(id),
    warehouse_id uuid NOT NULL REFERENCES warehouses(id),
    disposition varchar(16) NOT NULL CHECK (disposition IN ('RESTOCKABLE','DAMAGED')),
    quantity numeric(14,3) NOT NULL CHECK (quantity > 0),
    original_value numeric(20,6) CHECK (original_value >= 0),
    received_by uuid NOT NULL REFERENCES users(id),
    received_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
