ALTER TABLE purchase_orders DROP CONSTRAINT purchase_orders_status_check;
ALTER TABLE purchase_orders ADD CONSTRAINT purchase_orders_status_check
    CHECK (status IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CANCELLED', 'CLOSED'));

ALTER TABLE goods_receipt_items ADD COLUMN accepted_quantity NUMERIC(16,3);
UPDATE goods_receipt_items SET accepted_quantity = received_quantity;
ALTER TABLE goods_receipt_items ALTER COLUMN accepted_quantity SET NOT NULL;
ALTER TABLE goods_receipt_items ADD CONSTRAINT ck_receipt_accepted_quantity
    CHECK (accepted_quantity >= 0 AND accepted_quantity <= received_quantity);

WITH posted_by_item AS (
    SELECT item.purchase_order_item_id, SUM(item.received_quantity) AS quantity
    FROM goods_receipt_items item
    JOIN goods_receipts receipt ON receipt.id = item.goods_receipt_id
    WHERE receipt.status = 'POSTED'
    GROUP BY item.purchase_order_item_id
), order_progress AS (
    SELECT line.purchase_order_id,
           BOOL_AND(COALESCE(posted.quantity, 0) >= line.quantity) AS fully_received
    FROM purchase_order_items line
    LEFT JOIN posted_by_item posted ON posted.purchase_order_item_id = line.id
    GROUP BY line.purchase_order_id
    HAVING COUNT(posted.quantity) > 0
)
UPDATE purchase_orders po
SET status = CASE WHEN progress.fully_received THEN 'RECEIVED' ELSE 'PARTIALLY_RECEIVED' END
FROM order_progress progress
WHERE po.id = progress.purchase_order_id AND po.status = 'APPROVED';
