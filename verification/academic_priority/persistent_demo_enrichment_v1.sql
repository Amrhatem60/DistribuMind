\set ON_ERROR_STOP on

BEGIN;

LOCK TABLE system_settings IN SHARE ROW EXCLUSIVE MODE;
SELECT NOT EXISTS (SELECT 1 FROM system_settings WHERE key = 'academic_demo_enrichment_v1') AS apply_enrichment \gset
\if :apply_enrichment

-- 24 additional purchase orders: 8 in the December 1-14 presentation period,
-- 12 in July-November, and 4 open approved orders.
INSERT INTO purchase_orders(id,po_number,supplier_id,order_date,expected_delivery_date,status,subtotal,prepared_by)
SELECT ('82000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-PO-'||lpad((i+6)::text,4,'0'),
       ('64000000-0000-0000-0000-'||lpad(((i-1)%6+1)::text,12,'0'))::uuid,
       CASE WHEN i<=8 THEN date '2026-12-01'+((i-1)%14)
            ELSE date '2026-07-01'+(((i-9)*12)%153) END,
       CASE WHEN i<=8 THEN date '2026-12-03'+((i-1)%14)
            ELSE date '2026-07-05'+(((i-9)*12)%153) END,
       CASE WHEN i<=12 THEN 'RECEIVED'
            WHEN i<=20 THEN 'PARTIALLY_RECEIVED'
            ELSE 'APPROVED' END,
       0,
       '50000000-0000-0000-0000-000000000005'
FROM generate_series(1,24) i
ON CONFLICT (po_number) DO NOTHING;

INSERT INTO purchase_order_items(id,purchase_order_id,product_id,quantity,unit_cost,line_total)
SELECT ('83000000-0000-0000-0000-'||lpad(((po.i-1)*3+po.j)::text,12,'0'))::uuid,
       ('82000000-0000-0000-0000-'||lpad(po.i::text,12,'0'))::uuid,
       ('63000000-0000-0000-0000-'||lpad((((po.i-1)*3+po.j)%24+1)::text,12,'0'))::uuid,
       80+(po.i*6)+(po.j*5),
       round((18+po.i*2.75+po.j*1.25)::numeric,4),
       round((80+(po.i*6)+(po.j*5))*round((18+po.i*2.75+po.j*1.25)::numeric,4),2)
FROM (SELECT i,j FROM generate_series(1,24) i CROSS JOIN generate_series(1,3) j) po
ON CONFLICT (id) DO NOTHING;

UPDATE purchase_orders po
SET subtotal=(SELECT coalesce(sum(line_total),0) FROM purchase_order_items i WHERE i.purchase_order_id=po.id)
WHERE po.po_number LIKE 'DM-PO-%';

-- 20 posted receipts cover July-December. Four approved POs remain open.
INSERT INTO goods_receipts(id,receipt_number,purchase_order_id,received_date,warehouse_id,status,created_at,updated_at)
SELECT ('84000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-GR-'||lpad((i+6)::text,4,'0'),
       ('82000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       CASE WHEN i<=8 THEN date '2026-12-02'+((i-1)%13)
            ELSE date '2026-07-05'+(((i-9)*12)%153) END,
       ('62000000-0000-0000-0000-'||lpad(((i-1)%3+1)::text,12,'0'))::uuid,
       'POSTED',now(),now()
FROM generate_series(1,20) i
ON CONFLICT (receipt_number) DO NOTHING;

INSERT INTO goods_receipt_items(id,goods_receipt_id,purchase_order_item_id,received_quantity,accepted_quantity)
SELECT ('85000000-0000-0000-0000-'||lpad(((po.i-1)*3+po.j)::text,12,'0'))::uuid,
       ('84000000-0000-0000-0000-'||lpad(po.i::text,12,'0'))::uuid,
       ('83000000-0000-0000-0000-'||lpad(((po.i-1)*3+po.j)::text,12,'0'))::uuid,
       CASE WHEN po.i<=12 THEN 80+(po.i*6)+(po.j*5)
            ELSE 40+(po.i*3)+(po.j*2) END,
       CASE WHEN po.i<=12 THEN 80+(po.i*6)+(po.j*5)
            ELSE 40+(po.i*3)+(po.j*2) END
FROM (SELECT i,j FROM generate_series(1,20) i CROSS JOIN generate_series(1,3) j) po
ON CONFLICT (id) DO NOTHING;

-- Receipt operations and matching stock movements are posted in one transaction.
INSERT INTO inventory_operations(
 id,source_type,source_id,source_line_id,event,product_id,warehouse_id,quantity_delta,
 carrying_value_delta,unit_cost,currency,cost_provenance,valuation_state,payload_hash,recorded_at,effective_at,reviewer_id,reason
)
SELECT gri.id,'GOODS_RECEIPT',g.id,gri.id,'GOODS_RECEIPT',poi.product_id,g.warehouse_id,
       gri.accepted_quantity,gri.accepted_quantity*poi.unit_cost,poi.unit_cost,'EGP',
       'SYNTHETIC_RECEIPT','KNOWN',repeat(md5(gri.id::text),2),
       g.received_date::timestamp,g.received_date::timestamp,
       '50000000-0000-0000-0000-000000000003','Synthetic historical purchase receipt evidence'
FROM goods_receipts g
JOIN goods_receipt_items gri ON gri.goods_receipt_id=g.id
JOIN purchase_order_items poi ON poi.id=gri.purchase_order_item_id
WHERE g.receipt_number LIKE 'DM-GR-%'
ON CONFLICT DO NOTHING;

INSERT INTO stock_movements(
 id,product_id,warehouse_id,movement_type,quantity_delta,reference_type,reference_id,
 reason,created_at,created_by,unit_cost,operation_id
)
SELECT gen_random_uuid(),o.product_id,o.warehouse_id,'GOODS_RECEIPT',o.quantity_delta,
       'GOODS_RECEIPT',o.source_id,'Synthetic historical receipt posting',
       o.recorded_at,'50000000-0000-0000-0000-000000000005',o.unit_cost,o.id
FROM inventory_operations o
WHERE o.source_type='GOODS_RECEIPT'
  AND NOT EXISTS (SELECT 1 FROM stock_movements m WHERE m.operation_id=o.id)
ON CONFLICT DO NOTHING;

UPDATE stock_balances b
SET quantity=b.quantity+r.received,
    known_value=coalesce(b.known_value,0)+r.received_value,
    avg_cost_known=true,
    valuation_state='KNOWN',
    valuation_cutoff=now()
FROM (
 SELECT g.warehouse_id,poi.product_id,sum(gri.accepted_quantity) received,
        sum(gri.accepted_quantity*poi.unit_cost) received_value
 FROM goods_receipts g
 JOIN goods_receipt_items gri ON gri.goods_receipt_id=g.id
 JOIN purchase_order_items poi ON poi.id=gri.purchase_order_item_id
 WHERE g.receipt_number LIKE 'DM-GR-%'
 GROUP BY g.warehouse_id,poi.product_id
) r
WHERE b.warehouse_id=r.warehouse_id AND b.product_id=r.product_id;

-- 48 additional sales orders: 12 December, 24 fully/partially fulfilled,
-- and 12 confirmed/draft operational work.
INSERT INTO sales_orders(id,order_number,customer_id,sales_rep_id,warehouse_id,order_date,required_date,payment_type,status,subtotal,discount_total,total_amount,version)
SELECT ('86000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-SO-'||lpad((i+12)::text,4,'0'),
       ('65000000-0000-0000-0000-'||lpad(((i-1)%15+1)::text,12,'0'))::uuid,
       '50000000-0000-0000-0000-000000000009',
       ('62000000-0000-0000-0000-'||lpad(((i-1)%3+1)::text,12,'0'))::uuid,
       CASE WHEN i<=12 THEN date '2026-12-01'+((i-1)%14)
            ELSE date '2026-07-15'+(((i-13)*7)%145) END,
       CASE WHEN i<=12 THEN date '2026-12-03'+((i-1)%14)
            ELSE date '2026-07-20'+(((i-13)*7)%145) END,
       CASE WHEN i%4=0 THEN 'CASH' ELSE 'CREDIT' END,
       CASE WHEN i<=12 THEN CASE WHEN i%3=0 THEN 'INVOICED' WHEN i%3=1 THEN 'CONFIRMED' ELSE 'PARTIALLY_FULFILLED' END
            WHEN i<=36 THEN CASE WHEN i%5=0 THEN 'PARTIALLY_FULFILLED' ELSE 'INVOICED' END
            ELSE CASE WHEN i%2=0 THEN 'CONFIRMED' ELSE 'DRAFT' END END,
       round((i*240+1800)::numeric,2),
       CASE WHEN i%6=0 THEN round((i*240+1800)*0.03::numeric,2) ELSE 0 END,
       round((i*240+1800)-CASE WHEN i%6=0 THEN round((i*240+1800)*0.03::numeric,2) ELSE 0 END,2),
       1
FROM generate_series(1,48) i
ON CONFLICT (order_number) DO NOTHING;

INSERT INTO sales_order_items(id,sales_order_id,product_id,quantity,unit_price,discount,line_total,reserved_qty,fulfilled_qty,invoiced_qty,returned_qty)
SELECT ('87000000-0000-0000-0000-'||lpad(((i-1)*2+j)::text,12,'0'))::uuid,
       ('86000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('63000000-0000-0000-0000-'||lpad(((i-1+j)%24+1)::text,12,'0'))::uuid,
       4+(i%12)+j,
       round((80+i*9+j*18)::numeric,2),
       CASE WHEN i%6=0 THEN 10 ELSE 0 END,
       round((4+(i%12)+j)*round((80+i*9+j*18)::numeric,2)-CASE WHEN i%6=0 THEN 10 ELSE 0 END,2),
       CASE WHEN i>36 THEN 4+(i%12)+j ELSE 0 END,
       CASE WHEN i<=36 THEN 4+(i%12)+j ELSE 0 END,
       CASE WHEN i<=36 THEN 4+(i%12)+j ELSE 0 END,
       0
FROM (SELECT i,j FROM generate_series(1,48) i CROSS JOIN generate_series(1,2) j) t
ON CONFLICT (id) DO NOTHING;

-- Apply reservations for confirmed/draft operational orders.
UPDATE stock_balances b
SET reserved_qty=b.reserved_qty+r.reserved
FROM (
 SELECT w.id warehouse_id,soi.product_id,sum(soi.reserved_qty) reserved
 FROM sales_orders so JOIN sales_order_items soi ON soi.sales_order_id=so.id
 JOIN warehouses w ON w.id=so.warehouse_id
 WHERE so.status IN ('DRAFT','CONFIRMED','PARTIALLY_FULFILLED') AND soi.reserved_qty>0
 GROUP BY w.id,soi.product_id
) r
WHERE b.warehouse_id=r.warehouse_id AND b.product_id=r.product_id
  AND b.quantity>=b.reserved_qty+r.reserved;

-- Fulfilments and fulfilment items for 36 operationally completed or partial orders.
INSERT INTO fulfilments(id,fulfilment_number,sales_order_id,warehouse_id,status,fulfilled_at,fulfilled_by,created_at)
SELECT ('88000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-FUL-'||lpad((i+12)::text,4,'0'),
       ('86000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('62000000-0000-0000-0000-'||lpad(((i-1)%3+1)::text,12,'0'))::uuid,
       'FULFILLED',
       (so.required_date+interval '1 day')::timestamp,
       CASE WHEN i%3=0 THEN '50000000-0000-0000-0000-000000000008'::uuid
            WHEN i%3=1 THEN '50000000-0000-0000-0000-000000000006'::uuid
            ELSE '50000000-0000-0000-0000-000000000007'::uuid END,
       now()
FROM generate_series(1,36) i
JOIN sales_orders so ON so.id=('86000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
ON CONFLICT (fulfilment_number) DO NOTHING;

INSERT INTO fulfilment_items(id,fulfilment_id,sales_order_item_id,product_id,quantity,unit_cost,fulfilled_before)
SELECT ('89000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('88000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('87000000-0000-0000-0000-'||lpad(((i-1)*2+1)::text,12,'0'))::uuid,
       soi.product_id,
       CASE WHEN i<=12 AND i%3=2 THEN round(soi.quantity/2,3) ELSE soi.quantity END,
       round((32+i*3)::numeric,4),
       0
FROM generate_series(1,36) i
JOIN sales_order_items soi ON soi.id=('87000000-0000-0000-0000-'||lpad(((i-1)*2+1)::text,12,'0'))::uuid
ON CONFLICT (id) DO NOTHING;

-- Fulfilment inventory operations and matching ISSUE_OUT movements.
INSERT INTO inventory_operations(
 id,source_type,source_id,source_line_id,event,product_id,warehouse_id,quantity_delta,
 carrying_value_delta,unit_cost,currency,cost_provenance,valuation_state,payload_hash,recorded_at,effective_at,reviewer_id,reason
)
SELECT fi.id,'SALES_FULFILMENT',f.id,fi.id,'ISSUE_OUT',fi.product_id,f.warehouse_id,-fi.quantity,
       -(fi.quantity*fi.unit_cost),fi.unit_cost,'EGP','SYNTHETIC_FULFILMENT','KNOWN',
       repeat(md5(fi.id::text),2),f.fulfilled_at,f.fulfilled_at,
       '50000000-0000-0000-0000-000000000003','Synthetic fulfilment cost evidence'
FROM fulfilments f
JOIN fulfilment_items fi ON fi.fulfilment_id=f.id
WHERE f.fulfilment_number LIKE 'DM-FUL-%'
ON CONFLICT DO NOTHING;

UPDATE fulfilment_items fi
SET inventory_operation_id=fi.id
WHERE fi.id IN (SELECT id FROM inventory_operations WHERE source_type='SALES_FULFILMENT');

INSERT INTO stock_movements(
 id,product_id,warehouse_id,movement_type,quantity_delta,reference_type,reference_id,
 reason,created_at,created_by,unit_cost,operation_id
)
SELECT gen_random_uuid(),o.product_id,o.warehouse_id,'ISSUE_OUT',o.quantity_delta,
       'SALES_FULFILMENT',o.source_id,'Synthetic fulfilment issue',
       o.recorded_at,'50000000-0000-0000-0000-000000000003',o.unit_cost,o.id
FROM inventory_operations o
WHERE o.source_type='SALES_FULFILMENT'
  AND NOT EXISTS (SELECT 1 FROM stock_movements m WHERE m.operation_id=o.id)
ON CONFLICT DO NOTHING;

UPDATE stock_balances b
SET quantity=greatest(b.quantity-i.issue_qty,0),
    known_value=greatest(b.quantity-i.issue_qty,0)*coalesce(b.avg_cost,0),
    valuation_state=CASE WHEN greatest(b.quantity-i.issue_qty,0)=0 THEN 'EMPTY' ELSE 'KNOWN' END,
    valuation_cutoff=now()
FROM (
 SELECT f.warehouse_id,fi.product_id,sum(fi.quantity) issue_qty
 FROM fulfilments f JOIN fulfilment_items fi ON fi.fulfilment_id=f.id
 WHERE f.fulfilment_number LIKE 'DM-FUL-%'
 GROUP BY f.warehouse_id,fi.product_id
) i
WHERE b.warehouse_id=i.warehouse_id AND b.product_id=i.product_id;

-- 36 new invoices: 12 December, supported paid, partial, unpaid and overdue examples.
INSERT INTO invoices(id,invoice_number,customer_id,sales_order_id,issue_date,due_date,total_amount,amount_paid,status,version)
SELECT ('8A000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-INV-'||lpad((i+12)::text,4,'0'),
       so.customer_id,so.id,
       so.order_date+2,
       so.order_date+32,
       (SELECT line_total FROM sales_order_items x WHERE x.sales_order_id=so.id ORDER BY x.id LIMIT 1),
       CASE WHEN i%4=0 THEN (SELECT line_total FROM sales_order_items x WHERE x.sales_order_id=so.id ORDER BY x.id LIMIT 1)
            WHEN i%4=1 THEN round((SELECT line_total FROM sales_order_items x WHERE x.sales_order_id=so.id ORDER BY x.id LIMIT 1)*0.5,2)
            ELSE 0 END,
       CASE WHEN i%4=0 THEN 'PAID'
            WHEN i%4=1 THEN 'PARTIALLY_PAID'
            WHEN i%4=2 THEN 'UNPAID'
            ELSE 'OVERDUE' END,
       1
FROM generate_series(1,36) i
JOIN sales_orders so ON so.id=('86000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
ON CONFLICT (invoice_number) DO NOTHING;

INSERT INTO invoice_items(id,invoice_id,fulfilment_item_id,product_id,quantity,unit_price,line_total,discount_amount)
SELECT ('8B000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('8A000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('89000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       soi.product_id,fi.quantity,soi.unit_price,fi.quantity*soi.unit_price,0
FROM generate_series(1,36) i
JOIN fulfilment_items fi ON fi.id=('89000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
JOIN sales_order_items soi ON soi.id=fi.sales_order_item_id
ON CONFLICT (id) DO NOTHING;

INSERT INTO invoice_documents(invoice_id,snapshot)
SELECT i.id,invoice_document_snapshot(i.id,jsonb_build_object(
 'name','Example Distribution Company (Synthetic Demo)',
 'address','Synthetic business address, Cairo','taxNumber','SYNTHETIC-DEMO'),c.payment_terms_days,false)
FROM invoices i JOIN customers c ON c.id=i.customer_id
WHERE i.invoice_number LIKE 'DM-INV-%'
ON CONFLICT (invoice_id) DO NOTHING;

-- 36 payments: 24 allocated to invoices and 12 unapplied in customer accounts.
INSERT INTO payments(id,payment_number,customer_id,payment_date,amount,method,reference,status,version)
SELECT ('8C000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-PAY-'||lpad((i+12)::text,4,'0'),
       inv.customer_id,
       CASE WHEN i<=12 THEN date '2026-12-01'+((i-1)%14)
            ELSE inv.issue_date+10 END,
       CASE WHEN i<=24 THEN CASE WHEN i%4=0 THEN inv.total_amount
                                 WHEN i%4=1 THEN round(inv.total_amount*0.5,2)
                                 ELSE 500+(i*20) END
            ELSE 300+(i*35) END,
       'BANK_TRANSFER','Synthetic academic bank reference','RECORDED',1
FROM generate_series(1,36) i
JOIN invoices inv ON inv.id=('8A000000-0000-0000-0000-'||lpad(((i-1)%36+1)::text,12,'0'))::uuid
ON CONFLICT (payment_number) DO NOTHING;

INSERT INTO payment_allocations(id,payment_id,invoice_id,allocated_amount)
SELECT ('8D000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('8C000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('8A000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       CASE WHEN i%4=0 THEN inv.total_amount
            WHEN i%4=1 THEN round(inv.total_amount*0.5,2)
            ELSE least(inv.total_amount,500+(i*20)) END
FROM generate_series(1,24) i
JOIN invoices inv ON inv.id=('8A000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
ON CONFLICT (payment_id,invoice_id) DO NOTHING;

-- Eight approved returns: six restockable, two damaged.
INSERT INTO returns(id,return_number,customer_id,sales_order_id,invoice_id,status,reason,requested_by,inspected_by)
SELECT ('8E000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-RET-'||lpad((i+2)::text,4,'0'),
       inv.customer_id,inv.sales_order_id,inv.id,'APPROVED',
       CASE WHEN i<=6 THEN 'Synthetic restockable return' ELSE 'Synthetic damaged goods return' END,
       '50000000-0000-0000-0000-000000000009',
       CASE WHEN i%3=0 THEN '50000000-0000-0000-0000-000000000008'::uuid
            WHEN i%3=1 THEN '50000000-0000-0000-0000-000000000006'::uuid
            ELSE '50000000-0000-0000-0000-000000000007'::uuid END
FROM generate_series(1,8) i
JOIN invoices inv ON inv.id=('8A000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
ON CONFLICT (return_number) DO NOTHING;

INSERT INTO return_items(id,return_id,product_id,sales_order_item_id,fulfilment_item_id,quantity,disposition,restock_warehouse_id)
SELECT ('8F000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('8E000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       soi.product_id,soi.id,fi.id,1,
       CASE WHEN i<=6 THEN 'RESTOCKABLE' ELSE 'DAMAGED' END,
       CASE WHEN i<=6 THEN ('62000000-0000-0000-0000-'||lpad(((i-1)%3+1)::text,12,'0'))::uuid ELSE NULL END
FROM generate_series(1,8) i
JOIN returns r ON r.id=('8E000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
JOIN fulfilment_items fi ON fi.fulfilment_id=('88000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
JOIN sales_order_items soi ON soi.id=fi.sales_order_item_id
ON CONFLICT (id) DO NOTHING;

INSERT INTO sales_return_custody(return_item_id,warehouse_id,disposition,quantity,original_value,received_by)
SELECT ri.id,
       coalesce(ri.restock_warehouse_id,'62000000-0000-0000-0000-000000000001'),
       CASE WHEN ri.disposition='RESTOCKABLE' THEN 'RESTOCKABLE' ELSE 'DAMAGED' END,
       ri.quantity,round(40+i*3,2),
       CASE WHEN i%3=0 THEN '50000000-0000-0000-0000-000000000008'::uuid
            WHEN i%3=1 THEN '50000000-0000-0000-0000-000000000006'::uuid
            ELSE '50000000-0000-0000-0000-000000000007'::uuid END
FROM (SELECT generate_series(1,8) i) x
JOIN return_items ri ON ri.id=('8F000000-0000-0000-0000-'||lpad(x.i::text,12,'0'))::uuid
ON CONFLICT (return_item_id) DO NOTHING;

INSERT INTO credit_notes(credit_note_number,invoice_id,return_id,amount,status,created_at)
SELECT 'DM-CN-'||lpad((i+2)::text,4,'0'),
       inv.id,r.id,round(40+i*3,2),'APPROVED',
       CASE WHEN i<=4 THEN date '2026-12-01'+((i-1)*2) ELSE inv.issue_date+30 END
FROM generate_series(1,8) i
JOIN returns r ON r.id=('8E000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
JOIN invoices inv ON inv.id=r.invoice_id
ON CONFLICT (credit_note_number) DO NOTHING;

-- Ten completed legacy stock transfers, with source/destination movement evidence.
INSERT INTO stock_transfers(id,source_warehouse_id,destination_warehouse_id,status,notes,created_at,posted_at)
SELECT ('90000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('62000000-0000-0000-0000-'||lpad(((i-1)%3+1)::text,12,'0'))::uuid,
       ('62000000-0000-0000-0000-'||lpad((i%3+1)::text,12,'0'))::uuid,
       'POSTED','Synthetic completed inter-warehouse academic transfer',
       CASE WHEN i<=5 THEN date '2026-12-01'+((i-1)*2) ELSE date '2026-08-01'+(i*8) END,
       CASE WHEN i<=5 THEN date '2026-12-01'+((i-1)*2) ELSE date '2026-08-02'+(i*8) END
FROM generate_series(1,10) i
ON CONFLICT (id) DO NOTHING;

INSERT INTO stock_transfer_items(id,transfer_id,product_id,quantity)
SELECT ('91000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('90000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('63000000-0000-0000-0000-'||lpad(((i-1)%24+1)::text,12,'0'))::uuid,
       10+i
FROM generate_series(1,10) i
ON CONFLICT (id) DO NOTHING;

INSERT INTO inventory_operations(
 id,source_type,source_id,source_line_id,event,product_id,warehouse_id,quantity_delta,
 carrying_value_delta,unit_cost,currency,cost_provenance,valuation_state,payload_hash,recorded_at,effective_at,reviewer_id,reason
)
SELECT ('92000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'STOCK_TRANSFER',t.id,ti.id,'TRANSFER_OUT',ti.product_id,t.source_warehouse_id,-ti.quantity,
       -ti.quantity*coalesce(b.avg_cost,0),coalesce(b.avg_cost,0),'EGP','SYNTHETIC_TRANSFER','KNOWN',
       repeat(md5(ti.id::text),2),t.posted_at,t.posted_at,
       '50000000-0000-0000-0000-000000000003','Synthetic source transfer posting'
FROM generate_series(1,10) i
JOIN stock_transfers t ON t.id=('90000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
JOIN stock_transfer_items ti ON ti.transfer_id=t.id
JOIN stock_balances b ON b.product_id=ti.product_id AND b.warehouse_id=t.source_warehouse_id
ON CONFLICT DO NOTHING;

INSERT INTO inventory_operations(
 id,source_type,source_id,source_line_id,event,product_id,warehouse_id,quantity_delta,
 carrying_value_delta,unit_cost,currency,cost_provenance,valuation_state,payload_hash,recorded_at,effective_at,reviewer_id,reason
)
SELECT ('93000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'STOCK_TRANSFER',t.id,ti.id,'TRANSFER_IN',ti.product_id,t.destination_warehouse_id,ti.quantity,
       ti.quantity*coalesce(b.avg_cost,0),coalesce(b.avg_cost,0),'EGP','SYNTHETIC_TRANSFER','KNOWN',
       repeat(md5(ti.id::text||'-in'),2),t.posted_at,t.posted_at,
       '50000000-0000-0000-0000-000000000003','Synthetic destination transfer receipt'
FROM generate_series(1,10) i
JOIN stock_transfers t ON t.id=('90000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
JOIN stock_transfer_items ti ON ti.transfer_id=t.id
JOIN stock_balances b ON b.product_id=ti.product_id AND b.warehouse_id=t.source_warehouse_id
ON CONFLICT DO NOTHING;

INSERT INTO stock_movements(
 id,product_id,warehouse_id,movement_type,quantity_delta,reference_type,reference_id,
 reason,created_at,created_by,unit_cost,operation_id
)
SELECT gen_random_uuid(),o.product_id,o.warehouse_id,o.event,o.quantity_delta,
       'STOCK_TRANSFER',o.source_id,'Synthetic completed stock transfer',
       o.recorded_at,'50000000-0000-0000-0000-000000000003',o.unit_cost,o.id
FROM inventory_operations o
WHERE o.source_type='STOCK_TRANSFER'
  AND NOT EXISTS (SELECT 1 FROM stock_movements m WHERE m.operation_id=o.id)
ON CONFLICT DO NOTHING;

UPDATE stock_balances b
SET quantity=greatest(b.quantity-t.delta,0),
    known_value=greatest(b.quantity-t.delta,0)*coalesce(b.avg_cost,0),
    valuation_state=CASE WHEN greatest(b.quantity-t.delta,0)=0 THEN 'EMPTY' ELSE 'KNOWN' END,
    valuation_cutoff=now()
FROM (
 SELECT source_warehouse_id warehouse_id,product_id,-sum(quantity) delta
 FROM stock_transfers t JOIN stock_transfer_items i ON i.transfer_id=t.id
 WHERE t.status='POSTED' GROUP BY source_warehouse_id,product_id
 UNION ALL
 SELECT destination_warehouse_id,product_id,sum(quantity)
 FROM stock_transfers t JOIN stock_transfer_items i ON i.transfer_id=t.id
 WHERE t.status='POSTED' GROUP BY destination_warehouse_id,product_id
) t
WHERE b.warehouse_id=t.warehouse_id AND b.product_id=t.product_id;

-- 24 completed/pending delivery plans.
INSERT INTO delivery_plans(id,plan_number,planned_date,vehicle_id,driver_user_id,status,delivery_cost,created_at,dispatched_at,completed_at)
SELECT ('94000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-DP-'||lpad((i+12)::text,4,'0'),
       CASE WHEN i<=12 THEN date '2026-12-01'+((i-1)%14)
            ELSE date '2026-07-10'+(((i-13)*7)%140) END,
       ('69000000-0000-0000-0000-'||lpad(((i-1)%3+1)::text,12,'0'))::uuid,
       '50000000-0000-0000-0000-000000000011',
       CASE WHEN i<=16 THEN 'COMPLETED' ELSE 'ASSIGNED' END,
       450+(i*35),
       now(),
       CASE WHEN i<=16 THEN (CASE WHEN i<=12 THEN date '2026-12-01'+((i-1)%14) ELSE date '2026-07-10'+(((i-13)*7)%140) END)::timestamp ELSE NULL END,
       CASE WHEN i<=16 THEN (CASE WHEN i<=12 THEN date '2026-12-01'+((i-1)%14) ELSE date '2026-07-10'+(((i-13)*7)%140) END)::timestamp ELSE NULL END
FROM generate_series(1,24) i
ON CONFLICT (plan_number) DO NOTHING;

INSERT INTO sales_shipments(id,sales_order_id,status,picked_by,picked_at,pack_assignment_id,packed_at,delivered_by)
SELECT ('95000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('86000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       CASE WHEN i<=16 THEN 'DELIVERED' ELSE 'PACKED' END,
       '50000000-0000-0000-0000-000000000006',
       now()-interval '30 days',
       wa.id,
       now()-interval '29 days',
       CASE WHEN i<=16 THEN '50000000-0000-0000-0000-000000000011'::uuid ELSE NULL END
FROM generate_series(1,24) i
JOIN sales_orders so ON so.id=('86000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
JOIN warehouse_assignments wa ON wa.warehouse_id=so.warehouse_id AND wa.kind='PRIMARY_MANAGER' AND wa.ends_at IS NULL
ON CONFLICT (id) DO NOTHING;

INSERT INTO sales_shipment_items(shipment_id,sales_order_item_id,quantity)
SELECT ('95000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('87000000-0000-0000-0000-'||lpad(((i-1)*2+1)::text,12,'0'))::uuid,
       least(soi.quantity,10)
FROM generate_series(1,24) i
JOIN sales_order_items soi ON soi.id=('87000000-0000-0000-0000-'||lpad(((i-1)*2+1)::text,12,'0'))::uuid
ON CONFLICT DO NOTHING;

INSERT INTO delivery_stops(id,plan_id,sales_order_id,fulfilment_id,sales_shipment_id,stop_sequence,address_snapshot,status,delivered_at,proof_reference)
SELECT ('96000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('94000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('86000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       CASE WHEN i<=36 THEN ('88000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid ELSE NULL END,
       ('95000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       1,'Synthetic delivery address, Egypt',
       CASE WHEN i<=16 THEN 'DELIVERED' ELSE 'PENDING' END,
       CASE WHEN i<=16 THEN dp.planned_date::timestamp ELSE NULL END,
       CASE WHEN i<=16 THEN 'DM-PROOF-'||lpad(i::text,4,'0') ELSE NULL END
FROM generate_series(1,24) i
JOIN delivery_plans dp ON dp.id=('94000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
ON CONFLICT (plan_id,stop_sequence) DO NOTHING;

-- Rebalance six synthetic stock-health examples with matching ledger operations.
WITH targets(product_id,warehouse_id,quantity,reorder_level) AS (
 VALUES
 ('63000000-0000-0000-0000-000000000020'::uuid,'62000000-0000-0000-0000-000000000001'::uuid,0::numeric,60::numeric),
 ('63000000-0000-0000-0000-000000000021'::uuid,'62000000-0000-0000-0000-000000000002'::uuid,0::numeric,50::numeric),
 ('63000000-0000-0000-0000-000000000024'::uuid,'62000000-0000-0000-0000-000000000003'::uuid,0::numeric,20::numeric),
 ('63000000-0000-0000-0000-000000000022'::uuid,'62000000-0000-0000-0000-000000000001'::uuid,25::numeric,60::numeric),
 ('63000000-0000-0000-0000-000000000019'::uuid,'62000000-0000-0000-0000-000000000002'::uuid,30::numeric,50::numeric),
 ('63000000-0000-0000-0000-000000000023'::uuid,'62000000-0000-0000-0000-000000000003'::uuid,25::numeric,40::numeric)
), changes AS (
 SELECT b.id,b.product_id,b.warehouse_id,b.quantity current_qty,t.quantity target_qty,b.avg_cost,
        t.quantity-b.quantity delta,t.reorder_level
 FROM stock_balances b JOIN targets t ON t.product_id=b.product_id AND t.warehouse_id=b.warehouse_id
)
INSERT INTO inventory_operations(id,source_type,source_id,source_line_id,event,product_id,warehouse_id,
 quantity_delta,carrying_value_delta,unit_cost,currency,cost_provenance,valuation_state,payload_hash,
 recorded_at,effective_at,reviewer_id,reason)
SELECT ('A1000000-0000-0000-0000-'||lpad(row_number() over (order by product_id)::text,12,'0'))::uuid,
 'ADJUSTMENT',id,id,CASE WHEN delta<0 THEN 'ADJUSTMENT_OUT' ELSE 'ADJUSTMENT_IN' END,
 product_id,warehouse_id,delta,delta*coalesce(avg_cost,0),coalesce(avg_cost,0),'EGP',
 'SYNTHETIC_ADJUSTMENT',CASE WHEN target_qty=0 THEN 'EMPTY' ELSE 'KNOWN' END,
 repeat(md5(id::text),2),now(),now(),'50000000-0000-0000-0000-000000000003',
 'Synthetic stock-health correction'
FROM changes WHERE delta<>0;

WITH targets(product_id,warehouse_id,quantity,reorder_level) AS (
 VALUES
 ('63000000-0000-0000-0000-000000000020'::uuid,'62000000-0000-0000-0000-000000000001'::uuid,0::numeric,60::numeric),
 ('63000000-0000-0000-0000-000000000021'::uuid,'62000000-0000-0000-0000-000000000002'::uuid,0::numeric,50::numeric),
 ('63000000-0000-0000-0000-000000000024'::uuid,'62000000-0000-0000-0000-000000000003'::uuid,0::numeric,20::numeric),
 ('63000000-0000-0000-0000-000000000022'::uuid,'62000000-0000-0000-0000-000000000001'::uuid,25::numeric,60::numeric),
 ('63000000-0000-0000-0000-000000000019'::uuid,'62000000-0000-0000-0000-000000000002'::uuid,30::numeric,50::numeric),
 ('63000000-0000-0000-0000-000000000023'::uuid,'62000000-0000-0000-0000-000000000003'::uuid,25::numeric,40::numeric)
)
UPDATE stock_balances b SET quantity=t.quantity,reserved_qty=0,
 known_value=t.quantity*b.avg_cost,
 valuation_state=CASE WHEN t.quantity=0 THEN 'EMPTY' ELSE 'KNOWN' END,
 valuation_cutoff=now()
FROM targets t WHERE b.product_id=t.product_id AND b.warehouse_id=t.warehouse_id;

INSERT INTO inventory_reorder_levels(id,product_id,warehouse_id,reorder_level,target_quantity)
SELECT gen_random_uuid(),t.product_id,t.warehouse_id,t.reorder_level,t.reorder_level*2
FROM (VALUES
 ('63000000-0000-0000-0000-000000000020'::uuid,'62000000-0000-0000-0000-000000000001'::uuid,60::numeric),
 ('63000000-0000-0000-0000-000000000021'::uuid,'62000000-0000-0000-0000-000000000002'::uuid,50::numeric),
 ('63000000-0000-0000-0000-000000000024'::uuid,'62000000-0000-0000-0000-000000000003'::uuid,20::numeric),
 ('63000000-0000-0000-0000-000000000022'::uuid,'62000000-0000-0000-0000-000000000001'::uuid,60::numeric),
 ('63000000-0000-0000-0000-000000000019'::uuid,'62000000-0000-0000-0000-000000000002'::uuid,50::numeric),
 ('63000000-0000-0000-0000-000000000023'::uuid,'62000000-0000-0000-0000-000000000003'::uuid,40::numeric)
) t(product_id,warehouse_id,reorder_level)
ON CONFLICT DO NOTHING;

INSERT INTO stock_movements(id,product_id,warehouse_id,movement_type,quantity_delta,reference_type,reference_id,
 reason,created_at,created_by,unit_cost,operation_id)
SELECT gen_random_uuid(),o.product_id,o.warehouse_id,o.event,o.quantity_delta,'ADJUSTMENT',o.source_id,
 'Synthetic stock-health correction',now(),'50000000-0000-0000-0000-000000000003',o.unit_cost,o.id
FROM inventory_operations o
WHERE o.source_type='ADJUSTMENT'
  AND NOT EXISTS (SELECT 1 FROM stock_movements m WHERE m.operation_id=o.id);

-- Correct remaining stock value and reservation projection to authoritative balance values.
UPDATE stock_balances b
SET avg_cost=coalesce(b.avg_cost,0),
    avg_cost_known=b.avg_cost_known,
    known_value=CASE
        WHEN b.quantity=0 THEN 0
        ELSE b.quantity*b.avg_cost
    END,
    valuation_state=CASE WHEN b.quantity=0 THEN 'EMPTY' ELSE 'KNOWN' END,
    valuation_cutoff=now();

INSERT INTO system_settings(key,value,description)
VALUES (
 'academic_demo_enrichment_v1',
 '2026-07-to-2026-12 synthetic commercial enrichment',
 'Idempotent transactional demo enrichment marker'
) ON CONFLICT (key) DO NOTHING;

\endif
COMMIT;
