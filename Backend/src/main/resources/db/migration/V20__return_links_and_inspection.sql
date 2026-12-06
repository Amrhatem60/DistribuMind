ALTER TABLE return_items ADD COLUMN fulfilment_item_id uuid REFERENCES fulfilment_items(id) ON DELETE RESTRICT;
ALTER TABLE return_items DROP CONSTRAINT return_items_disposition_check;
ALTER TABLE return_items ADD CONSTRAINT return_items_disposition_check
    CHECK (disposition IN ('PENDING', 'RESTOCKABLE', 'DAMAGED', 'REJECTED'));
CREATE INDEX ix_return_items_fulfilment ON return_items(fulfilment_item_id);
CREATE INDEX ix_returns_invoice ON returns(invoice_id);
