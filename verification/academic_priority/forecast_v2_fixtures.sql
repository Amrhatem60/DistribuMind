-- Temporary forecast-only cohort, executed only after the priority runner proves disposable identity.
BEGIN;
CREATE TEMP TABLE fx_products ON COMMIT DROP AS
SELECT gen_random_uuid() id, name, code, ending, starts
FROM (VALUES ('Stable excess inventory','STABLE',900,1),
             ('Growing demand','GROWTH',350,1),
             ('Weekly retail cycle','SEASON',500,1),
             ('Intermittent replacement parts','SBA',100,1),
             ('Low stock and depletion','DEPLETED',0,1),
             ('Incomplete opening history','MISSING',18,55)) f(name,code,ending,starts);

CREATE TEMP TABLE fx_scope ON COMMIT DROP AS
SELECT (SELECT id FROM warehouses WHERE code='CAI') warehouse,
       (SELECT id FROM users WHERE email='demo.manager@distribumind.test') actor,
       (SELECT id FROM customers ORDER BY id LIMIT 1) customer,
       (SELECT category_id FROM products WHERE sku='DM-0008') category,
       (SELECT unit_id FROM products WHERE sku='DM-0008') unit;

INSERT INTO products(id,sku,name,description,category_id,unit_id,status)
SELECT p.id,'FX2-'||p.code,'Synthetic · '||p.name,'Forecast V2 isolated validation fixture',s.category,s.unit,'ACTIVE'
FROM fx_products p CROSS JOIN fx_scope s;

CREATE TEMP TABLE fx_issues ON COMMIT DROP AS
SELECT p.id product,p.code,g.i,
       ((now() AT TIME ZONE 'Africa/Cairo')::date-420+g.i-1) AS issue_day,
       gen_random_uuid() sale,gen_random_uuid() line,gen_random_uuid() fulfilment,
       gen_random_uuid() fulfilment_line,gen_random_uuid() operation,
       CASE p.code
         WHEN 'STABLE' THEN 9 + mod(g.i,3)
         WHEN 'GROWTH' THEN 4 + g.i/18 + mod(g.i,3)
         WHEN 'SEASON' THEN (ARRAY[4,6,5,7,10,18,23])[1+mod(g.i-1,7)]
         WHEN 'SBA' THEN CASE WHEN mod(g.i*37,17)<3 THEN 5+mod(g.i,6) ELSE 0 END
         WHEN 'DEPLETED' THEN CASE WHEN g.i>413 THEN 0 ELSE 6 END
         WHEN 'MISSING' THEN 4+mod(g.i,4)
       END quantity
FROM fx_products p CROSS JOIN generate_series(1,420) g(i)
WHERE g.i>=p.starts;
DELETE FROM fx_issues WHERE quantity=0;

INSERT INTO sales_orders(id,order_number,customer_id,sales_rep_id,warehouse_id,order_date,required_date,payment_type,status,subtotal,total_amount)
SELECT i.sale,'FX2-'||i.code||'-'||i.i,s.customer,s.actor,s.warehouse,i.issue_day,i.issue_day,'CASH','FULFILLED',i.quantity*20,i.quantity*20
FROM fx_issues i CROSS JOIN fx_scope s;
INSERT INTO sales_order_items(id,sales_order_id,product_id,quantity,unit_price,line_total,fulfilled_qty)
SELECT line,sale,product,quantity,20,quantity*20,quantity FROM fx_issues;

INSERT INTO fulfilments(id,fulfilment_number,sales_order_id,warehouse_id,status,fulfilled_at,fulfilled_by)
SELECT i.fulfilment,'FX2-F-'||i.code||'-'||i.i,i.sale,s.warehouse,'FULFILLED',(i.issue_day+time '13:00') AT TIME ZONE 'Africa/Cairo',s.actor
FROM fx_issues i CROSS JOIN fx_scope s;

CREATE TEMP TABLE fx_start ON COMMIT DROP AS
SELECT p.*,gen_random_uuid() operation,
       (now() AT TIME ZONE 'Africa/Cairo')::date-420+p.starts-1 AS opening_day,
       coalesce((SELECT sum(quantity) FROM fx_issues i WHERE i.product=p.id),0)+p.ending AS opening
FROM fx_products p;

INSERT INTO inventory_operations(id,source_type,source_id,source_line_id,event,product_id,warehouse_id,
 quantity_delta,carrying_value_delta,unit_cost,cost_provenance,valuation_state,payload_hash,recorded_at,effective_at,reviewer_id,reason)
SELECT p.operation,'ADJUSTMENT',p.operation,p.operation,'ADJUSTMENT_IN',p.id,s.warehouse,
       p.opening,p.opening*12,12,'SYNTHETIC_V2','KNOWN',repeat(md5(p.operation::text),2),
       (p.opening_day+time '08:00') AT TIME ZONE 'Africa/Cairo',(p.opening_day+time '08:00') AT TIME ZONE 'Africa/Cairo',s.actor,'Forecast validation opening'
FROM fx_start p CROSS JOIN fx_scope s
UNION ALL
SELECT i.operation,'SALES_FULFILMENT',i.fulfilment,i.fulfilment_line,'ISSUE_OUT',i.product,s.warehouse,
       -i.quantity,-i.quantity*12,12,'SYNTHETIC_V2',
       CASE WHEN i.code='DEPLETED' AND i.i=413 THEN 'EMPTY' ELSE 'KNOWN' END,
       repeat(md5(i.operation::text),2),(i.issue_day+time '13:00') AT TIME ZONE 'Africa/Cairo',
       (i.issue_day+time '13:00') AT TIME ZONE 'Africa/Cairo',s.actor,'Forecast validation fulfilment'
FROM fx_issues i CROSS JOIN fx_scope s;

INSERT INTO fulfilment_items(id,fulfilment_id,sales_order_item_id,product_id,quantity,unit_cost,fulfilled_before,inventory_operation_id)
SELECT fulfilment_line,fulfilment,line,product,quantity,12,0,operation FROM fx_issues;

INSERT INTO stock_movements(id,product_id,warehouse_id,movement_type,quantity_delta,reference_type,reference_id,
 reason,created_at,created_by,unit_cost,operation_id)
SELECT gen_random_uuid(),o.product_id,o.warehouse_id,o.event,o.quantity_delta,o.source_type,o.source_id,o.reason,o.recorded_at,o.reviewer_id,o.unit_cost,o.id
FROM inventory_operations o JOIN fx_products p ON p.id=o.product_id WHERE o.cost_provenance='SYNTHETIC_V2';

INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,reserved_qty,avg_cost,avg_cost_known,valuation_state,known_value,updated_at)
SELECT gen_random_uuid(),p.id,s.warehouse,p.ending,0,CASE WHEN p.ending=0 THEN 0 ELSE 12 END,true,
       CASE WHEN p.ending=0 THEN 'EMPTY' ELSE 'KNOWN' END,p.ending*12,now()
FROM fx_products p CROSS JOIN fx_scope s;

INSERT INTO sales_orders(order_number,customer_id,sales_rep_id,warehouse_id,order_date,required_date,payment_type,status,subtotal,total_amount)
SELECT 'FX2-OPEN',s.customer,s.actor,s.warehouse,current_date,current_date+3,'CREDIT','CONFIRMED',140,140
FROM fx_scope s;
INSERT INTO sales_order_items(sales_order_id,product_id,quantity,unit_price,line_total,reserved_qty)
SELECT o.id,p.id,7,20,140,7 FROM sales_orders o CROSS JOIN fx_products p
WHERE o.order_number='FX2-OPEN' AND p.code='STABLE';
INSERT INTO inventory_operations(id,source_type,source_id,source_line_id,event,product_id,warehouse_id,quantity_delta,
 reservation_delta,cost_provenance,valuation_state,payload_hash,reason)
SELECT gen_random_uuid(),'SALES_ORDER',o.id,i.id,'RESERVE',i.product_id,o.warehouse_id,0,i.reserved_qty,
 'SYNTHETIC_V2','KNOWN',repeat(md5(i.id::text),2),'Forecast validation open reservation'
FROM sales_orders o JOIN sales_order_items i ON i.sales_order_id=o.id WHERE o.order_number='FX2-OPEN';
UPDATE stock_balances b SET reserved_qty=7 FROM fx_products p CROSS JOIN fx_scope s
WHERE b.product_id=p.id AND b.warehouse_id=s.warehouse AND p.code='STABLE';

INSERT INTO purchase_orders(po_number,supplier_id,order_date,expected_delivery_date,status,subtotal,prepared_by)
SELECT f.code,(SELECT id FROM suppliers ORDER BY id LIMIT 1),current_date,current_date+5,f.status,f.quantity*12,
       (SELECT id FROM users WHERE email='demo.purchasing@distribumind.test')
FROM (VALUES ('FX2-APPROVED','APPROVED',60),('FX2-PROPOSED','DRAFT',400)) f(code,status,quantity);
INSERT INTO purchase_order_items(purchase_order_id,product_id,quantity,unit_cost,line_total)
SELECT po.id,p.id,po.subtotal/12,12,po.subtotal FROM purchase_orders po CROSS JOIN fx_products p
WHERE po.po_number IN ('FX2-APPROVED','FX2-PROPOSED') AND p.code='STABLE';
INSERT INTO receiving_plans(id,purchase_order_id,default_warehouse_id,reason,state)
SELECT gen_random_uuid(),po.id,s.warehouse,'Forecast validation planned receipt',
       CASE WHEN po.status='APPROVED' THEN 'ACTIVE' ELSE 'PROPOSED' END
FROM purchase_orders po CROSS JOIN fx_scope s WHERE po.po_number IN ('FX2-APPROVED','FX2-PROPOSED');
INSERT INTO receiving_allocations(plan_id,order_item_id,warehouse_id,quantity)
SELECT r.id,i.id,r.default_warehouse_id,i.quantity
FROM receiving_plans r JOIN purchase_orders po ON po.id=r.purchase_order_id
JOIN purchase_order_items i ON i.purchase_order_id=po.id WHERE po.po_number IN ('FX2-APPROVED','FX2-PROPOSED');

DO $$
BEGIN
 IF EXISTS (
   SELECT 1 FROM fx_products p JOIN stock_balances b ON b.product_id=p.id
   WHERE b.quantity <> (SELECT sum(m.quantity_delta) FROM stock_movements m WHERE m.product_id=p.id)
      OR b.known_value <> (SELECT sum(o.carrying_value_delta) FROM inventory_operations o WHERE o.product_id=p.id)
      OR b.reserved_qty <> (SELECT coalesce(sum(i.reserved_qty),0) FROM sales_order_items i WHERE i.product_id=p.id)
 ) THEN RAISE EXCEPTION 'Fixture ledger, valuation or reservation mismatch'; END IF;
END $$;
COMMIT;
