\pset format aligned
\pset tuples_only off

SELECT 'identity' AS check_name,
       current_database() AS database,
       current_user AS user_name,
       inet_server_port() AS port,
       substring(version() from 'PostgreSQL ([0-9]+)') AS major;

SELECT 'counts' AS check_name,
       (SELECT count(*) FROM warehouses) AS warehouses,
       (SELECT count(*) FROM products) AS products,
       (SELECT count(*) FROM suppliers) AS suppliers,
       (SELECT count(*) FROM customers) AS customers,
       (SELECT count(*) FROM users) AS users,
       (SELECT count(*) FROM sales_orders) AS sales_orders,
       (SELECT count(*) FROM invoices) AS invoices,
       (SELECT count(*) FROM payments) AS payments,
       (SELECT count(*) FROM stock_balances) AS stock_balances;

SELECT 'flyway' AS check_name,
       string_agg(version, ',' ORDER BY installed_rank) AS versions
FROM flyway_schema_history
WHERE success;

SELECT 'stock_integrity' AS check_name,
       count(*) FILTER (WHERE quantity < 0) AS negative_balances,
       count(*) FILTER (WHERE reserved_qty < 0 OR reserved_qty > quantity) AS invalid_reservations,
       count(*) FILTER (WHERE quantity=0) AS out_of_stock_balances,
       count(*) FILTER (WHERE quantity>0 AND quantity-reserved_qty<=reorder_level) AS low_stock_balances
FROM stock_balances b
LEFT JOIN inventory_reorder_levels r USING(product_id,warehouse_id);

SELECT 'sales_totals' AS check_name,
       coalesce(sum(total_amount),0) AS issued_invoice_total,
       coalesce(sum(amount_paid),0) AS recorded_amount_paid
FROM invoices;

SELECT 'payment_totals' AS check_name,
       coalesce(sum(amount),0) AS recorded_payments,
       coalesce(sum(allocated_amount),0) AS allocated_payments
FROM payments p
CROSS JOIN LATERAL (
    SELECT coalesce(sum(a.allocated_amount),0) AS allocated_amount
    FROM payment_allocations a WHERE a.payment_id=p.id
) allocation;

SELECT 'invoice_statuses' AS check_name,status,count(*) AS invoice_count
FROM invoices GROUP BY status ORDER BY status;

SELECT 'delivery' AS check_name,
       count(*) FILTER (WHERE status='COMPLETED') AS completed_plans,
       count(*) FILTER (WHERE status='ASSIGNED') AS assigned_plans,
       (SELECT count(*) FROM delivery_stops WHERE status='DELIVERED') AS delivered_stops,
       (SELECT count(*) FROM delivery_stops WHERE status='PENDING') AS pending_stops
FROM delivery_plans;

SELECT 'returns' AS check_name,
       count(*) AS approved_returns,
       coalesce(sum(amount),0) AS approved_credit_amount
FROM credit_notes WHERE status='APPROVED';

SELECT 'inventory_value' AS check_name,
       coalesce(sum(known_value),0) AS known_inventory_value,
       count(*) FILTER (WHERE valuation_state='KNOWN') AS known_balances,
       count(*) FILTER (WHERE valuation_state='INCOMPLETE') AS incomplete_balances,
       count(*) FILTER (WHERE valuation_state='EMPTY') AS empty_balances
FROM stock_balances;

SELECT 'enrichment_counts' AS check_name,
       (SELECT count(*) FROM purchase_orders) AS purchase_orders,
       (SELECT count(*) FROM sales_orders) AS sales_orders,
       (SELECT count(*) FROM fulfilments) AS fulfilments,
       (SELECT count(*) FROM invoices) AS invoices,
       (SELECT count(*) FROM payments) AS payments,
       (SELECT count(*) FROM stock_transfers) AS stock_transfers,
       (SELECT count(*) FROM delivery_plans) AS delivery_plans,
       (SELECT count(*) FROM returns) AS returns;

SELECT 'december_activity' AS check_name,
       (SELECT count(*) FROM purchase_orders WHERE order_date BETWEEN '2026-12-01' AND '2026-12-14') AS purchase_orders,
       (SELECT count(*) FROM goods_receipts WHERE received_date BETWEEN '2026-12-01' AND '2026-12-14') AS goods_receipts,
       (SELECT count(*) FROM sales_orders WHERE order_date BETWEEN '2026-12-01' AND '2026-12-14') AS sales_orders,
       (SELECT count(*) FROM invoices WHERE issue_date BETWEEN '2026-12-01' AND '2026-12-14') AS invoices,
       (SELECT count(*) FROM payments WHERE payment_date BETWEEN '2026-12-01' AND '2026-12-14') AS payments,
       (SELECT count(*) FROM delivery_stops s JOIN delivery_plans p ON p.id=s.plan_id
        WHERE s.status='DELIVERED' AND p.planned_date BETWEEN '2026-12-01' AND '2026-12-14') AS delivered_stops;

SELECT 'credit_reconciliation' AS check_name,
       (SELECT coalesce(sum(amount),0) FROM credit_notes WHERE status='APPROVED') AS approved_credit_ledger,
       (SELECT coalesce(sum(LEAST(i.total_amount-paid.paid, credit.applied)),0)
        FROM invoices i
        LEFT JOIN LATERAL (
            SELECT coalesce(sum(a.allocated_amount),0) AS paid
            FROM sales_ar_payment_totals a JOIN payments p ON p.id=a.payment_id
            WHERE a.invoice_id=i.id AND p.status='RECORDED'
        ) paid ON true
        LEFT JOIN LATERAL (
            SELECT coalesce(sum(c.applied),0) AS applied
            FROM sales_ar_credit_totals c WHERE c.invoice_id=i.id
        ) credit ON true) AS receivable_credit_impact;

SELECT 'cash_reconciliation' AS check_name,
       (SELECT coalesce(sum(amount),0) FROM payments) AS recorded_payments,
       (SELECT coalesce(sum(allocated_amount),0) FROM payment_allocations) AS allocated_payments,
       (SELECT coalesce(sum(p.amount-coalesce(a.applied,0)),0)
        FROM payments p LEFT JOIN LATERAL (
            SELECT coalesce(sum(allocated_amount),0) AS applied
            FROM sales_ar_payment_totals WHERE payment_id=p.id
        ) a ON true) AS unapplied_payments;

SELECT 'stock_health_reconciliation' AS check_name,
       (SELECT count(*) FROM inventory_stock_health WHERE status='LOW_STOCK') AS low_stock,
       (SELECT count(*) FROM inventory_stock_health WHERE status='OUT_OF_STOCK') AS out_of_stock,
       (SELECT coalesce(sum(known_value),0) FROM stock_balances) AS known_inventory_value;
