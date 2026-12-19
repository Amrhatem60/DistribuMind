BEGIN READ ONLY;

SELECT 'population' AS check_name, (SELECT count(*) FROM sales_orders) AS sales_orders,
       (SELECT count(*) FROM invoices) AS invoices, (SELECT count(*) FROM payments) AS payments,
       (SELECT count(*) FROM stock_transfers WHERE status IN ('POSTED','CLOSED')) AS completed_transfers,
       (SELECT count(*) FROM delivery_plans) AS delivery_plans,
       (SELECT count(*) FROM stock_movements) AS stock_movements;

WITH ar AS (
    SELECT i.id,i.total_amount,coalesce(p.paid,0) AS paid,coalesce(c.credit,0) AS credit
    FROM invoices i LEFT JOIN LATERAL (
        SELECT sum(a.allocated_amount) AS paid FROM sales_ar_payment_totals a JOIN payments p ON p.id=a.payment_id
        WHERE a.invoice_id=i.id AND p.status='RECORDED'
    ) p ON true LEFT JOIN LATERAL (
        SELECT sum(a.applied) AS credit FROM sales_ar_credit_totals a WHERE a.invoice_id=i.id
    ) c ON true
    WHERE i.status IN ('ISSUED','UNPAID','PARTIALLY_PAID','PAID','OVERDUE')
)
SELECT 'financial_totals' AS check_name,sum(total_amount) AS invoice_headers,sum(paid) AS allocations,
       (SELECT sum(amount) FROM payments WHERE status='RECORDED') AS receipts,
       (SELECT sum(amount) FROM payments WHERE status='RECORDED')-sum(paid) AS unapplied_cash,
       (SELECT sum(amount) FROM credit_notes WHERE status='APPROVED') AS credit_ledger,
       sum(least(credit,greatest(total_amount-paid,0))) AS credit_impact,
       sum(greatest(total_amount-paid-credit,0)) AS outstanding,
       (SELECT sum(known_value) FROM stock_balances) AS known_inventory_value FROM ar;

SELECT 'credit_detail' AS check_name,n.credit_note_number,i.invoice_number,n.amount,
       least(n.amount,greatest(i.total_amount - coalesce(p.paid,0),0)) AS original_invoice_capacity,
       n.amount-coalesce(c.applied,0) AS managed_available
FROM credit_notes n JOIN invoices i ON i.id=n.invoice_id
LEFT JOIN LATERAL (
    SELECT sum(a.allocated_amount) paid FROM sales_ar_payment_totals a JOIN payments p ON p.id=a.payment_id
    WHERE p.status='RECORDED' AND a.invoice_id=i.id
) p ON true LEFT JOIN LATERAL (
    SELECT sum(a.amount_delta) AS applied FROM sales_ar_settlements a WHERE a.credit_note_id=n.id
) c ON true WHERE n.status='APPROVED' AND EXISTS (SELECT 1 FROM sales_customer_credits x WHERE x.credit_note_id=n.id)
ORDER BY n.credit_note_number;

SELECT 'legacy_credit_gap' AS check_name,n.credit_note_number,i.invoice_number,n.amount,
       greatest(n.amount-greatest(i.total_amount-coalesce(p.paid,0),0),0) AS excess_credit
FROM credit_notes n JOIN invoices i ON i.id=n.invoice_id
LEFT JOIN LATERAL (
    SELECT sum(a.allocated_amount) paid FROM sales_ar_payment_totals a JOIN payments p ON p.id=a.payment_id
    WHERE p.status='RECORDED' AND a.invoice_id=i.id
) p ON true WHERE n.status='APPROVED' AND NOT EXISTS (SELECT 1 FROM sales_customer_credits x WHERE x.credit_note_id=n.id)
ORDER BY n.credit_note_number;

WITH lines AS (
    SELECT i.id,coalesce(sum(item.line_total),0) AS amounts,
           sum(CASE WHEN op.id IS NOT NULL THEN -op.carrying_value_delta*item.quantity/nullif(fi.quantity,0)
                    ELSE round(item.quantity*fi.unit_cost,2) END) AS costs,
           count(*) FILTER (WHERE item.id IS NOT NULL AND
             CASE WHEN op.id IS NOT NULL THEN op.carrying_value_delta IS NULL ELSE fi.unit_cost IS NULL END) AS missing
    FROM invoices i LEFT JOIN invoice_items item ON item.invoice_id=i.id
    LEFT JOIN fulfilment_items fi ON fi.id=item.fulfilment_item_id
    LEFT JOIN inventory_operations op ON op.id=fi.inventory_operation_id
    GROUP BY i.id
)
SELECT 'invoice_coverage' AS check_name,i.invoice_number,i.issue_date,i.total_amount,l.amounts AS item_sales,
       i.total_amount-l.amounts AS unattributed_sales,l.costs AS recorded_cost,l.missing AS unknown_cost_lines
FROM invoices i JOIN lines l ON l.id=i.id
WHERE i.status IN ('ISSUED','UNPAID','PARTIALLY_PAID','PAID','OVERDUE')
  AND (i.issue_date>='2026-12-01' OR i.total_amount<>l.amounts OR l.missing>0)
ORDER BY i.issue_date,i.invoice_number;

SELECT 'fixture_integrity' AS check_name,
 (SELECT count(*) FROM stock_balances WHERE reserved_qty<0 OR reserved_qty>quantity OR quantity<0) AS invalid_balances,
 (SELECT count(*) FROM payment_allocations a JOIN payments p ON p.id=a.payment_id JOIN invoices i ON i.id=a.invoice_id
  WHERE p.customer_id<>i.customer_id) AS cross_customer_allocations,
 (SELECT count(*) FROM payment_allocations a JOIN payments p ON p.id=a.payment_id JOIN invoices i ON i.id=a.invoice_id
  WHERE p.payment_date<i.issue_date) AS legacy_payment_before_invoice,
 (SELECT count(*) FROM invoice_items ii JOIN fulfilment_items fi ON fi.id=ii.fulfilment_item_id
  WHERE ii.quantity>fi.quantity OR ii.product_id<>fi.product_id) AS invalid_invoice_items,
 (SELECT count(*) FROM invoices i WHERE NOT EXISTS (
     SELECT 1 FROM delivery_stops s WHERE s.sales_order_id=i.sales_order_id AND s.status='DELIVERED'
       AND s.proof_reference IS NOT NULL AND (s.delivered_at AT TIME ZONE 'Africa/Cairo')::date<=i.issue_date
 )) AS invoices_without_timely_proof,
 (SELECT count(*) FROM stock_transfers t WHERE t.status IN ('POSTED','CLOSED') AND
  (SELECT count(*) FROM stock_movements m WHERE m.reference_id=t.id AND m.movement_type IN ('TRANSFER_IN','TRANSFER_OUT'))=0
 ) AS completed_transfers_without_movements;

SELECT 'sales_states' AS check_name,status,count(*) FROM sales_orders GROUP BY status ORDER BY status;

SELECT 'legacy_transfer' AS check_name,t.id,t.status,
       sum(m.quantity_delta) AS net_quantity,count(m.id) AS movement_count,
       count(m.operation_id) AS captured_value_operations,sum(op.carrying_value_delta) AS net_carrying_value
FROM stock_transfers t LEFT JOIN stock_movements m ON m.reference_id=t.id
    AND m.movement_type IN ('TRANSFER_IN','TRANSFER_OUT')
LEFT JOIN inventory_operations op ON op.id=m.operation_id
WHERE t.status IN ('POSTED','CLOSED')
GROUP BY t.id,t.status ORDER BY t.id;

SELECT 'return_coverage' AS check_name,
       count(*) FILTER (WHERE ri.fulfilment_item_id IS NULL) AS missing_original_line,
       count(*) FILTER (WHERE ri.quantity>fi.quantity OR ri.product_id<>fi.product_id) AS original_line_mismatches,
       count(*) FILTER (WHERE c.return_item_id IS NULL AND ri.disposition IN ('RESTOCKABLE','DAMAGED')) AS missing_custody
FROM return_items ri LEFT JOIN fulfilment_items fi ON fi.id=ri.fulfilment_item_id
LEFT JOIN sales_return_custody c ON c.return_item_id=ri.id;
COMMIT;
