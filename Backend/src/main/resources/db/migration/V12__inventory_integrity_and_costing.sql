ALTER TABLE stock_balances
    ADD COLUMN IF NOT EXISTS reserved_qty numeric(16,3) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS avg_cost_known boolean NOT NULL DEFAULT false;

ALTER TABLE system_settings
    ADD COLUMN IF NOT EXISTS description text;

UPDATE stock_balances
SET avg_cost_known = true
WHERE avg_cost <> 0 OR quantity = 0;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'ck_stock_balance_reserved_qty'
          AND conrelid = 'stock_balances'::regclass
    ) THEN
        ALTER TABLE stock_balances
            ADD CONSTRAINT ck_stock_balance_reserved_qty
            CHECK (reserved_qty >= 0 AND reserved_qty <= quantity);
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_stock_movements_created_by'
          AND conrelid = 'stock_movements'::regclass
    ) THEN
        ALTER TABLE stock_movements
            ADD CONSTRAINT fk_stock_movements_created_by
            FOREIGN KEY (created_by) REFERENCES users(id)
            ON DELETE SET NULL
            NOT VALID;
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS document_sequences (
    doc_type varchar(30) NOT NULL,
    year integer NOT NULL,
    prefix varchar(10) NOT NULL,
    next_value bigint NOT NULL DEFAULT 1 CHECK (next_value > 0),
    PRIMARY KEY (doc_type, year)
);

INSERT INTO system_settings(key, value, description)
VALUES
    ('over_receipt_tolerance_pct', '0', 'Maximum percentage received above ordered quantity'),
    ('reservation_enabled', 'true', 'Reserve available stock when a sales order is confirmed'),
    ('max_discount_pct', '10', 'Discount percentage above which manager approval is required'),
    ('default_payment_terms_days', '30', 'Default invoice payment term in days'),
    ('allow_vehicle_overload_override', 'false', 'Allow authorized vehicle capacity overrides')
ON CONFLICT (key) DO NOTHING;
