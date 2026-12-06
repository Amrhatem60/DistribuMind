ALTER TABLE stock_transfers DROP CONSTRAINT stock_transfers_status_check;
ALTER TABLE stock_transfers ADD CONSTRAINT stock_transfers_status_check
    CHECK (status IN ('DRAFT', 'IN_TRANSIT', 'POSTED', 'CANCELLED'));
