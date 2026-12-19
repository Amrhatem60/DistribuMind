\set ON_ERROR_STOP on
BEGIN;
SET LOCAL lock_timeout='5s';
LOCK TABLE system_settings IN SHARE ROW EXCLUSIVE MODE;
DO $$
DECLARE data_path text := replace(current_setting('data_directory'),chr(92),'/');
BEGIN
    IF NOT (
        (current_database()='academic_demo' AND current_user='academic_demo' AND inet_server_port()=55492
         AND data_path LIKE '%/DistribuMind-Priority/artifacts/academic-demo/postgresql')
        OR
        (current_database()='academic_priority' AND current_user='academic_priority' AND inet_server_port()=55491
         AND data_path LIKE '%/DistribuMind-Priority/artifacts/academic-priority/databases/final-release-verify-%')
    ) OR NOT EXISTS (SELECT 1 FROM system_settings WHERE key='academic_demo_enrichment_v1') THEN
        RAISE EXCEPTION 'Requires the guarded enriched academic demo or its isolated restored copy';
    END IF;
END $$;

SELECT NOT EXISTS (SELECT 1 FROM system_settings WHERE key='academic_demo_credit_reconciliation_v1') AS apply_credit_fix \gset
\if :apply_credit_fix
LOCK TABLE credit_notes, sales_customer_credits, sales_ar_settlements, payment_allocations IN SHARE ROW EXCLUSIVE MODE;
CREATE TEMP TABLE demo_credit_fix ON COMMIT DROP AS
SELECT n.id AS note_id,n.credit_note_number,i.id AS invoice_id,n.amount,
       least(n.amount,greatest(i.total_amount-coalesce(p.paid,0),0)) AS applied
FROM credit_notes n JOIN invoices i ON i.id=n.invoice_id
JOIN returns r ON r.id=n.return_id AND r.invoice_id=i.id AND r.customer_id=i.customer_id
LEFT JOIN LATERAL (
    SELECT sum(a.allocated_amount) AS paid FROM sales_ar_payment_totals a JOIN payments p ON p.id=a.payment_id
    WHERE a.invoice_id=i.id AND p.status='RECORDED' AND p.customer_id=i.customer_id
) p ON true
WHERE n.status='APPROVED' AND n.credit_note_number IN (
    'DM-CN-0001','DM-CN-0002','DM-CN-0003','DM-CN-0004','DM-CN-0005',
    'DM-CN-0006','DM-CN-0007','DM-CN-0008','DM-CN-0009','DM-CN-0010'
) AND NOT EXISTS (SELECT 1 FROM sales_customer_credits c WHERE c.credit_note_id=n.id);

DO $$
BEGIN
    IF (SELECT count(*)=10 AND count(DISTINCT invoice_id)=10 AND sum(amount)=529 AND sum(applied)=366
        FROM demo_credit_fix) IS DISTINCT FROM true
        OR NOT EXISTS (SELECT 1 FROM users u JOIN user_roles m ON m.user_id=u.id JOIN roles r ON r.id=m.role_id
            WHERE u.id='50000000-0000-0000-0000-000000000004' AND u.is_active AND r.name='FINANCE') THEN
        RAISE EXCEPTION 'Unexpected legacy credit population, current balances, or demo Finance identity';
    END IF;
END $$;

INSERT INTO sales_customer_credits(credit_note_id) SELECT note_id FROM demo_credit_fix;
INSERT INTO sales_ar_settlements(id,invoice_id,credit_note_id,amount_delta,posted_by)
SELECT gen_random_uuid(),invoice_id,note_id,applied,'50000000-0000-0000-0000-000000000004'
FROM demo_credit_fix WHERE applied>0;

INSERT INTO audit_events(id,user_id,action,entity_type,entity_id,summary,created_at)
SELECT gen_random_uuid(),'50000000-0000-0000-0000-000000000004','ACADEMIC_DEMO_CREDIT_RECONCILED','INVOICE',
       invoice_id::text,'Synthetic legacy credit migrated to managed ledger: '||credit_note_number,now()
FROM demo_credit_fix;
INSERT INTO system_settings(key,value,description)
VALUES ('academic_demo_credit_reconciliation_v1','529 ledger; 366 applied; 163 available',
        'Additive synthetic legacy credit reconciliation against existing invoice balances.');
\endif
COMMIT;
