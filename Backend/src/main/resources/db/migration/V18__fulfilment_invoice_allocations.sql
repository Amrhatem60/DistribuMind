ALTER TABLE fulfilment_items ADD COLUMN fulfilled_before numeric(14,3);

WITH offsets AS (
    SELECT item.id, COALESCE(SUM(item.quantity) OVER (
        PARTITION BY item.sales_order_item_id
        ORDER BY fulfilment.fulfilled_at NULLS LAST, fulfilment.created_at, fulfilment.id, item.id
        ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING
    ), 0) AS previous_quantity
    FROM fulfilment_items item JOIN fulfilments fulfilment ON fulfilment.id = item.fulfilment_id
)
UPDATE fulfilment_items item SET fulfilled_before = offsets.previous_quantity
FROM offsets WHERE offsets.id = item.id;

ALTER TABLE fulfilment_items ALTER COLUMN fulfilled_before SET NOT NULL;
ALTER TABLE fulfilment_items ADD CONSTRAINT ck_fulfilment_previous_quantity CHECK (fulfilled_before >= 0);
ALTER TABLE invoice_items ADD COLUMN discount_amount numeric(14,2) NOT NULL DEFAULT 0
    CHECK (discount_amount >= 0);
CREATE INDEX ix_invoice_items_fulfilment ON invoice_items(fulfilment_item_id);
CREATE INDEX ix_payment_allocations_invoice ON payment_allocations(invoice_id);
CREATE INDEX ix_credit_notes_invoice ON credit_notes(invoice_id);
