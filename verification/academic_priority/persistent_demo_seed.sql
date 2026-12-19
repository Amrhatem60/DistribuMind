\set ON_ERROR_STOP on
BEGIN;
LOCK TABLE system_settings IN SHARE ROW EXCLUSIVE MODE;
SELECT NOT EXISTS (SELECT 1 FROM system_settings WHERE key = 'academic_demo_dataset_v1') AS apply_seed \gset
\if :apply_seed
CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO units(id,code,name,allows_decimal)
VALUES
 ('60000000-0000-0000-0000-000000000001','EA','Each',false),
 ('60000000-0000-0000-0000-000000000002','BOX','Box',false),
 ('60000000-0000-0000-0000-000000000003','KG','Kilogram',true)
ON CONFLICT (code) DO NOTHING;

INSERT INTO categories(id,name,description,active)
VALUES
 ('61000000-0000-0000-0000-000000000001','Food Staples','Dry food and staple goods',true),
 ('61000000-0000-0000-0000-000000000002','Beverages','Soft drinks and bottled beverages',true),
 ('61000000-0000-0000-0000-000000000003','Personal Care','Hygiene and personal care products',true),
 ('61000000-0000-0000-0000-000000000004','Cleaning','Household and commercial cleaning products',true),
 ('61000000-0000-0000-0000-000000000005','Packaging','Packaging and disposable products',true),
 ('61000000-0000-0000-0000-000000000006','Office & Admin','Office and administrative supplies',true)
ON CONFLICT (id) DO NOTHING;

INSERT INTO warehouses(id,code,name,address,city,description,active,operational_active,created_at,updated_at)
VALUES
 ('62000000-0000-0000-0000-000000000001','CAI','Cairo Distribution Center','10 Industrial Road','Cairo','Primary Cairo synthetic distribution warehouse',true,false,now(),now()),
 ('62000000-0000-0000-0000-000000000002','GZA','Giza Distribution Center','25 West Ring Road','Giza','Giza synthetic distribution warehouse',true,false,now(),now()),
 ('62000000-0000-0000-0000-000000000003','ALX','Alexandria Distribution Center','8 Port District Road','Alexandria','Alexandria synthetic distribution warehouse',true,false,now(),now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO users(id,full_name,email,password_hash,is_active,activation_pending)
VALUES
 ('50000000-0000-0000-0000-000000000001','Demo Super Admin','demo.super@distribumind.test',crypt(gen_random_uuid()::text,gen_salt('bf')),true,false),
 ('50000000-0000-0000-0000-000000000002','Demo Administrator','demo.admin@distribumind.test',crypt(gen_random_uuid()::text,gen_salt('bf')),true,false),
 ('50000000-0000-0000-0000-000000000003','Cairo Wholesale Manager','demo.manager@distribumind.test',crypt(gen_random_uuid()::text,gen_salt('bf')),true,false),
 ('50000000-0000-0000-0000-000000000004','Senior Finance Officer','demo.finance@distribumind.test',crypt(gen_random_uuid()::text,gen_salt('bf')),true,false),
 ('50000000-0000-0000-0000-000000000005','Procurement Officer','demo.purchasing@distribumind.test',crypt(gen_random_uuid()::text,gen_salt('bf')),true,false),
 ('50000000-0000-0000-0000-000000000006','Cairo Warehouse Primary','demo.warehouse.cairo@distribumind.test',crypt(gen_random_uuid()::text,gen_salt('bf')),true,false),
 ('50000000-0000-0000-0000-000000000007','Giza Warehouse Primary','demo.warehouse.giza@distribumind.test',crypt(gen_random_uuid()::text,gen_salt('bf')),true,false),
 ('50000000-0000-0000-0000-000000000008','Alexandria Warehouse Primary','demo.warehouse.alex@distribumind.test',crypt(gen_random_uuid()::text,gen_salt('bf')),true,false),
 ('50000000-0000-0000-0000-000000000009','Wholesale Sales Representative','demo.sales@distribumind.test',crypt(gen_random_uuid()::text,gen_salt('bf')),true,false),
 ('50000000-0000-0000-0000-000000000010','Delivery Coordinator','demo.delivery.coordinator@distribumind.test',crypt(gen_random_uuid()::text,gen_salt('bf')),true,false),
 ('50000000-0000-0000-0000-000000000011','Assigned Delivery Driver','demo.driver@distribumind.test',crypt(gen_random_uuid()::text,gen_salt('bf')),true,false)
ON CONFLICT (email) DO NOTHING;

INSERT INTO user_roles(user_id,role_id)
SELECT u.id,r.id FROM users u JOIN roles r ON (
    (u.email='demo.super@distribumind.test' AND r.name='SUPER_ADMIN')
 OR (u.email='demo.admin@distribumind.test' AND r.name='ADMIN')
 OR (u.email='demo.manager@distribumind.test' AND r.name='MANAGER')
 OR (u.email='demo.finance@distribumind.test' AND r.name='FINANCE')
 OR (u.email='demo.purchasing@distribumind.test' AND r.name='PURCHASING')
 OR (u.email='demo.warehouse.cairo@distribumind.test' AND r.name='WAREHOUSE')
 OR (u.email='demo.warehouse.giza@distribumind.test' AND r.name='WAREHOUSE')
 OR (u.email='demo.warehouse.alex@distribumind.test' AND r.name='WAREHOUSE')
 OR (u.email='demo.sales@distribumind.test' AND r.name='SALES_REP')
 OR (u.email='demo.delivery.coordinator@distribumind.test' AND r.name='DELIVERY_COORDINATOR')
 OR (u.email='demo.driver@distribumind.test' AND r.name='DELIVERY')
) ON CONFLICT DO NOTHING;

INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
SELECT w.id,u.id,
       'PRIMARY_MANAGER',
       (SELECT id FROM users WHERE email='demo.manager@distribumind.test'),
       'Synthetic academic demo primary assignment'
FROM warehouses w JOIN users u ON
    (w.code='CAI' AND u.email='demo.warehouse.cairo@distribumind.test')
 OR (w.code='GZA' AND u.email='demo.warehouse.giza@distribumind.test')
 OR (w.code='ALX' AND u.email='demo.warehouse.alex@distribumind.test')
ON CONFLICT DO NOTHING;

UPDATE warehouses SET operational_active=true,updated_at=now()
WHERE code IN ('CAI','GZA','ALX');

INSERT INTO products(id,sku,name,description,category_id,unit_id,status,weight,volume,dispatch_dimensions_verified)
SELECT ('63000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-'||lpad(i::text,4,'0'),
       (ARRAY[
        'Premium Egyptian Rice','Sunflower Oil','Basmati Rice','Pasta 500g','Canned Tomatoes','White Sugar',
        'Orange Juice','Mineral Water','Soft Cola','Iced Tea','Apple Juice','Sparkling Water',
        'Hand Wash','Shampoo','Toothpaste','Bar Soap','Laundry Detergent','Dish Wash',
        'Shopping Bags','Food Containers','Paper Cups','Facial Tissue','A4 Copy Paper','Printer Labels'
       ])[i],
       'Synthetic fictional wholesale product for academic demonstration.',
       ('61000000-0000-0000-0000-'||lpad(((i-1)/4+1)::text,12,'0'))::uuid,
       CASE WHEN i<=20 THEN '60000000-0000-0000-0000-000000000001'::uuid
            WHEN i<=22 THEN '60000000-0000-0000-0000-000000000002'::uuid
            ELSE '60000000-0000-0000-0000-000000000003'::uuid END,
       'ACTIVE',
       0.250+(i%5)*0.125,
       0.001+(i%4)*0.002,
       true
FROM generate_series(1,24) i
ON CONFLICT (sku) DO NOTHING;

INSERT INTO suppliers(id,name,contact_person,email,phone,address,tax_number,active)
VALUES
 ('64000000-0000-0000-0000-000000000001','Nile Foods Supply','Mona Hassan','supply1@example.invalid','+20 100 111 2001','Cairo Free Zone','SY-1001',true),
 ('64000000-0000-0000-0000-000000000002','Delta Beverage Group','Omar Adel','supply2@example.invalid','+20 100 111 2002','Giza Industrial Area','SY-1002',true),
 ('64000000-0000-0000-0000-000000000003','Cairo Home Care','Nadia Salem','supply3@example.invalid','+20 100 111 2003','Nasr City','SY-1003',true),
 ('64000000-0000-0000-0000-000000000004','Alexandria Packaging','Youssef Karim','supply4@example.invalid','+20 100 111 2004','Alexandria Port','SY-1004',true),
 ('64000000-0000-0000-0000-000000000005','Pyramid Paperworks','Hana Ibrahim','supply5@example.invalid','+20 100 111 2005','Obour City','SY-1005',true),
 ('64000000-0000-0000-0000-000000000006','Suez Trading House','Ahmed Lotfy','supply6@example.invalid','+20 100 111 2006','Suez Industrial Zone','SY-1006',true)
ON CONFLICT (id) DO NOTHING;

INSERT INTO customers(id,code,name,contact_name,phone,email,address,credit_limit,payment_terms_days,sales_rep_id,is_active)
SELECT ('65000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'CUST-'||lpad(i::text,3,'0'),
       (ARRAY[
        'Cairo Central Market','Giza Family Stores','Alexandria Retail Hub','Heliopolis Grocers',
        'Maadi Wholesale','October City Foods','Suez Coastal Market','Damanhur Retail',
        'Tanta Distribution','Mansoura Stores','Hurghada Supplies','Luxor Market',
        'New Cairo Pantry','6th October Wholesale','North Coast Retail'
       ])[i],
       'Synthetic Contact '||i,
       '+20 122 000 0'||lpad(i::text,3,'0'),
       'customer'||lpad(i::text,2,'0')||'@example.invalid',
       'Synthetic Egyptian address '||i,
       25000+(i%5)*5000,
       CASE WHEN i%3=0 THEN 15 ELSE 30 END,
       (SELECT id FROM users WHERE email='demo.sales@distribumind.test'),
       true
FROM generate_series(1,15) i
ON CONFLICT (code) DO NOTHING;

INSERT INTO price_lists(id,name,currency_code,valid_from,valid_to,is_active)
VALUES ('66000000-0000-0000-0000-000000000001','Academic 2026 Wholesale Prices','EGP','2026-01-01','2026-12-31',true)
ON CONFLICT (id) DO NOTHING;

INSERT INTO price_list_items(id,price_list_id,product_id,min_qty,unit_price)
SELECT ('67000000-0000-0000-0000-'||lpad(p.i::text,12,'0'))::uuid,
       '66000000-0000-0000-0000-000000000001',
       p.id,0,round((45+p.i*3.75)::numeric,2)
FROM (
 SELECT i, ('63000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid AS id
 FROM generate_series(1,24) i
) p
ON CONFLICT (price_list_id,product_id,min_qty) DO NOTHING;

INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,reserved_qty,updated_at,avg_cost,avg_cost_known,valuation_state,known_value,valuation_cutoff)
SELECT ('68000000-0000-0000-0000-'||lpad(((i-1)*3+j)::text,12,'0'))::uuid,
       ('63000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('62000000-0000-0000-0000-'||lpad(j::text,12,'0'))::uuid,
       CASE WHEN i=24 THEN 0 WHEN i=23 THEN (j*8) ELSE 180+(i*13+j*29) END,
       CASE WHEN i<=8 AND j=1 THEN 8 ELSE 0 END,
       now()-(j%2)*interval '2 days',
       round((25+i*2.25)::numeric,4),
       true,
       CASE WHEN i=24 THEN 'EMPTY' ELSE 'KNOWN' END,
       CASE
         WHEN i=24 THEN 0
         WHEN i=23 THEN (j*8)*round((25+i*2.25)::numeric,4)
         ELSE (180+(i*13+j*29))*round((25+i*2.25)::numeric,4)
       END,
       now()
FROM generate_series(1,24) i CROSS JOIN generate_series(1,3) j
ON CONFLICT (product_id,warehouse_id) DO NOTHING;

INSERT INTO inventory_reorder_levels(id,product_id,warehouse_id,reorder_level,target_quantity)
SELECT gen_random_uuid(),
       ('63000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('62000000-0000-0000-0000-'||lpad(j::text,12,'0'))::uuid,
       CASE WHEN i=24 THEN 20 WHEN i=23 THEN 40 ELSE 60 END,
       CASE WHEN i=24 THEN 80 WHEN i=23 THEN 120 ELSE 180 END
FROM generate_series(1,24) i CROSS JOIN generate_series(1,3) j
ON CONFLICT DO NOTHING;

INSERT INTO vehicles(id,registration_number,capacity,capacity_unit,volume_capacity_m3,is_active)
VALUES
 ('69000000-0000-0000-0000-000000000001','DM-Cairo-101',3500,'kg',18,true),
 ('69000000-0000-0000-0000-000000000002','DM-Giza-102',2800,'kg',15,true),
 ('69000000-0000-0000-0000-000000000003','DM-Alex-103',4200,'kg',22,true)
ON CONFLICT (registration_number) DO NOTHING;

INSERT INTO purchase_orders(id,po_number,supplier_id,order_date,expected_delivery_date,status,subtotal,prepared_by)
SELECT ('6A000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-PO-'||lpad(i::text,4,'0'),
       ('64000000-0000-0000-0000-'||lpad(((i-1)%6+1)::text,12,'0'))::uuid,
       current_date-120+(i*12),
       current_date-110+(i*12),
       CASE WHEN i<=3 THEN 'RECEIVED' WHEN i<=5 THEN 'PARTIALLY_RECEIVED' ELSE 'APPROVED' END,
       0,
       (SELECT id FROM users WHERE email='demo.purchasing@distribumind.test')
FROM generate_series(1,6) i
ON CONFLICT (po_number) DO NOTHING;

INSERT INTO purchase_order_items(id,purchase_order_id,product_id,quantity,unit_cost,line_total)
SELECT ('6B000000-0000-0000-0000-'||lpad(((po.i-1)*4+po.j)::text,12,'0'))::uuid,
       ('6A000000-0000-0000-0000-'||lpad(po.i::text,12,'0'))::uuid,
       ('63000000-0000-0000-0000-'||lpad(((po.i-1)*4+po.j)::text,12,'0'))::uuid,
       100+(po.i*10),
       round((20+po.i*3+po.j)::numeric,4),
       round((100+(po.i*10))*round((20+po.i*3+po.j)::numeric,4),2)
FROM (SELECT i, j FROM generate_series(1,6) i CROSS JOIN generate_series(1,4) j) po
ON CONFLICT (id) DO NOTHING;

UPDATE purchase_orders po
SET subtotal=(SELECT coalesce(sum(line_total),0) FROM purchase_order_items i WHERE i.purchase_order_id=po.id)
WHERE po.po_number LIKE 'DM-PO-%';

INSERT INTO goods_receipts(id,receipt_number,purchase_order_id,received_date,warehouse_id,status,created_at,updated_at)
SELECT ('6C000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-GR-'||lpad(i::text,4,'0'),
       ('6A000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       current_date-115+(i*12),
       ('62000000-0000-0000-0000-'||lpad(((i-1)%3+1)::text,12,'0'))::uuid,
       CASE WHEN i<=5 THEN 'POSTED' ELSE 'DRAFT' END,
       now(),now()
FROM generate_series(1,6) i
ON CONFLICT (receipt_number) DO NOTHING;

INSERT INTO goods_receipt_items(id,goods_receipt_id,purchase_order_item_id,received_quantity,accepted_quantity)
SELECT ('6D000000-0000-0000-0000-'||lpad(((po.i-1)*4+po.j)::text,12,'0'))::uuid,
       ('6C000000-0000-0000-0000-'||lpad(po.i::text,12,'0'))::uuid,
       ('6B000000-0000-0000-0000-'||lpad(((po.i-1)*4+po.j)::text,12,'0'))::uuid,
       CASE WHEN po.i=5 AND po.j=4 THEN 60 ELSE 100+(po.i*5) END,
       CASE WHEN po.i=5 AND po.j=4 THEN 50 ELSE 100+(po.i*5) END
FROM (SELECT i, j FROM generate_series(1,5) i CROSS JOIN generate_series(1,4) j) po
ON CONFLICT (id) DO NOTHING;

UPDATE stock_balances b
SET quantity=b.quantity+r.received,
    known_value=coalesce(b.known_value,0)+r.received_value,
    avg_cost_known=true,
    valuation_state='KNOWN',
    valuation_cutoff=now()
FROM (
    SELECT g.warehouse_id,poi.product_id,
           sum(gri.accepted_quantity) AS received,
           sum(gri.accepted_quantity*poi.unit_cost) AS received_value
    FROM goods_receipts g
    JOIN goods_receipt_items gri ON gri.goods_receipt_id=g.id
    JOIN purchase_order_items poi ON poi.id=gri.purchase_order_item_id
    WHERE g.status='POSTED'
    GROUP BY g.warehouse_id,poi.product_id
) r
WHERE b.warehouse_id=r.warehouse_id AND b.product_id=r.product_id;

BEGIN;
INSERT INTO inventory_operations(
    id,source_type,source_id,source_line_id,event,product_id,warehouse_id,
    quantity_delta,carrying_value_delta,unit_cost,currency,cost_provenance,
    valuation_state,payload_hash,recorded_at,effective_at,reviewer_id,reason
)
SELECT gri.id,
       'GOODS_RECEIPT',
       g.id,
       gri.id,
       'GOODS_RECEIPT',
       poi.product_id,
       g.warehouse_id,
       gri.accepted_quantity,
       gri.accepted_quantity*poi.unit_cost,
       poi.unit_cost,
       'EGP',
       'SYNTHETIC_RECEIPT',
       'KNOWN',
       repeat(md5(gri.id::text),2),
       now()-(i*5)*interval '1 day',
       now()-(i*5)*interval '1 day',
       (SELECT id FROM users WHERE email='demo.manager@distribumind.test'),
       'Synthetic academic receipt opening evidence'
FROM generate_series(1,5) i
JOIN goods_receipts g ON g.id=('6C000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid
JOIN goods_receipt_items gri ON gri.goods_receipt_id=g.id
JOIN purchase_order_items poi ON poi.id=gri.purchase_order_item_id
CROSS JOIN generate_series(1,1) j
ON CONFLICT DO NOTHING;

INSERT INTO stock_movements(
    id,product_id,warehouse_id,movement_type,quantity_delta,reference_type,reference_id,
    reason,created_at,created_by,unit_cost,operation_id
)
SELECT gen_random_uuid(),o.product_id,o.warehouse_id,'GOODS_RECEIPT',o.quantity_delta,
       'GOODS_RECEIPT',o.source_id,'Synthetic academic receipt posting',
       o.recorded_at,(SELECT id FROM users WHERE email='demo.purchasing@distribumind.test'),
       o.unit_cost,o.id
FROM inventory_operations o
WHERE o.source_type='GOODS_RECEIPT'
ON CONFLICT DO NOTHING;
COMMIT;

INSERT INTO sales_orders(id,order_number,customer_id,sales_rep_id,warehouse_id,order_date,required_date,payment_type,status,subtotal,discount_total,total_amount,version)
SELECT ('70000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-SO-'||lpad(i::text,4,'0'),
       ('65000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       (SELECT id FROM users WHERE email='demo.sales@distribumind.test'),
       ('62000000-0000-0000-0000-'||lpad(((i-1)%3+1)::text,12,'0'))::uuid,
       current_date-150+(i*9),
       current_date-145+(i*9),
       CASE WHEN i%4=0 THEN 'CASH' ELSE 'CREDIT' END,
       'INVOICED',
       round((i*350+900)::numeric,2),
       0,
       round((i*350+900)::numeric,2),
       1
FROM generate_series(1,12) i
ON CONFLICT (order_number) DO NOTHING;

INSERT INTO sales_order_items(id,sales_order_id,product_id,quantity,unit_price,discount,line_total,reserved_qty,fulfilled_qty,invoiced_qty,returned_qty)
SELECT ('71000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('70000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('63000000-0000-0000-0000-'||lpad(((i-1)%24+1)::text,12,'0'))::uuid,
       5+i,
       round((90+i*18)::numeric,2),
       0,
       round((5+i)*round((90+i*18)::numeric,2),2),
       0,
       5+i,
       5+i,
       0
FROM generate_series(1,12) i
ON CONFLICT (id) DO NOTHING;

INSERT INTO fulfilments(id,fulfilment_number,sales_order_id,warehouse_id,status,fulfilled_at,fulfilled_by,created_at)
SELECT ('72000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-FUL-'||lpad(i::text,4,'0'),
       ('70000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('62000000-0000-0000-0000-'||lpad(((i-1)%3+1)::text,12,'0'))::uuid,
       'FULFILLED',
       (current_date-145+(i*9))::timestamp,
       (SELECT id FROM users WHERE email='demo.warehouse.cairo@distribumind.test'),
       now()
FROM generate_series(1,12) i
ON CONFLICT (fulfilment_number) DO NOTHING;

INSERT INTO fulfilment_items(id,fulfilment_id,sales_order_item_id,product_id,quantity,unit_cost,fulfilled_before)
SELECT ('73000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('72000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('71000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('63000000-0000-0000-0000-'||lpad(((i-1)%24+1)::text,12,'0'))::uuid,
       5+i,
       round((40+i*7)::numeric,4),
       0
FROM generate_series(1,12) i
ON CONFLICT (id) DO NOTHING;

UPDATE stock_balances b
SET quantity=greatest(b.quantity-f.quantity,0),
    known_value=CASE
        WHEN greatest(b.quantity-f.quantity,0)=0 THEN 0
        ELSE greatest(b.quantity-f.quantity,0)*b.avg_cost
    END,
    valuation_state=CASE WHEN greatest(b.quantity-f.quantity,0)=0 THEN 'EMPTY' ELSE 'KNOWN' END,
    valuation_cutoff=now()
FROM (
    SELECT f.warehouse_id,fi.product_id,sum(fi.quantity) AS quantity
    FROM fulfilments f
    JOIN fulfilment_items fi ON fi.fulfilment_id=f.id
    WHERE f.status='FULFILLED'
    GROUP BY f.warehouse_id,fi.product_id
) f
WHERE b.warehouse_id=f.warehouse_id AND b.product_id=f.product_id;

BEGIN;
INSERT INTO inventory_operations(
    id,source_type,source_id,source_line_id,event,product_id,warehouse_id,
    quantity_delta,carrying_value_delta,unit_cost,currency,cost_provenance,
    valuation_state,payload_hash,recorded_at,effective_at,reviewer_id,reason
)
SELECT fi.id,
       'SALES_FULFILMENT',
       f.id,
       fi.id,
       'ISSUE_OUT',
       fi.product_id,
       f.warehouse_id,
       -fi.quantity,
       -(fi.quantity*fi.unit_cost),
       fi.unit_cost,
       'EGP',
       'SYNTHETIC_FULFILMENT',
       'KNOWN',
       repeat(md5(fi.id::text),2),
       f.fulfilled_at,
       f.fulfilled_at,
       (SELECT id FROM users WHERE email='demo.manager@distribumind.test'),
       'Synthetic academic fulfilment cost evidence'
FROM fulfilments f
JOIN fulfilment_items fi ON fi.fulfilment_id=f.id
WHERE f.status='FULFILLED'
ON CONFLICT DO NOTHING;

UPDATE fulfilment_items fi
SET inventory_operation_id=fi.id
WHERE EXISTS (
    SELECT 1 FROM inventory_operations o
    WHERE o.id=fi.id AND o.source_type='SALES_FULFILMENT'
);

INSERT INTO stock_movements(
    id,product_id,warehouse_id,movement_type,quantity_delta,reference_type,reference_id,
    reason,created_at,created_by,unit_cost,operation_id
)
SELECT gen_random_uuid(),o.product_id,o.warehouse_id,'ISSUE_OUT',o.quantity_delta,
       'SALES_FULFILMENT',o.source_id,'Synthetic academic fulfilment issue',
       o.recorded_at,(SELECT id FROM users WHERE email='demo.manager@distribumind.test'),
       o.unit_cost,o.id
FROM inventory_operations o
WHERE o.source_type='SALES_FULFILMENT'
ON CONFLICT DO NOTHING;
COMMIT;

INSERT INTO invoices(id,invoice_number,customer_id,sales_order_id,issue_date,due_date,total_amount,amount_paid,status,version)
SELECT ('74000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-INV-'||lpad(i::text,4,'0'),
       ('65000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('70000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       current_date-140+(i*9),
       current_date-110+(i*9),
       round((i*350+900)::numeric,2),
       CASE WHEN i=1 THEN round((i*350+900)::numeric,2)
            WHEN i=2 OR i=3 THEN round((i*350+900)*0.5::numeric,2)
            ELSE 0 END,
       CASE WHEN i=1 THEN 'PAID'
            WHEN i=2 OR i=3 THEN 'PARTIALLY_PAID'
            WHEN i>=9 THEN 'OVERDUE'
            ELSE 'UNPAID' END,
       1
FROM generate_series(1,12) i
ON CONFLICT (invoice_number) DO NOTHING;

INSERT INTO invoice_items(id,invoice_id,fulfilment_item_id,product_id,quantity,unit_price,line_total,discount_amount)
SELECT ('75000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('74000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('73000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('63000000-0000-0000-0000-'||lpad(((i-1)%24+1)::text,12,'0'))::uuid,
       5+i,
       round((90+i*18)::numeric,2),
       round((5+i)*round((90+i*18)::numeric,2),2),
       0
FROM generate_series(1,12) i
ON CONFLICT (id) DO NOTHING;

INSERT INTO payments(id,payment_number,customer_id,payment_date,amount,method,reference,status,version)
SELECT ('76000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-PAY-'||lpad(i::text,4,'0'),
       ('65000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       current_date-20+(i*3),
       CASE WHEN i=1 THEN round((i*350+900)::numeric,2)
            WHEN i=2 OR i=3 THEN round((i*350+900)*0.5::numeric,2)
            ELSE 500 END,
       'BANK_TRANSFER',
       'Synthetic bank reference',
       'RECORDED',
       1
FROM generate_series(1,12) i
ON CONFLICT (payment_number) DO NOTHING;

INSERT INTO payment_allocations(id,payment_id,invoice_id,allocated_amount)
SELECT ('77000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('76000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('74000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       CASE WHEN i=1 THEN round((i*350+900)::numeric,2)
            WHEN i=2 OR i=3 THEN round((i*350+900)*0.5::numeric,2)
            ELSE 0 END
FROM generate_series(1,3) i
ON CONFLICT (payment_id,invoice_id) DO NOTHING;

INSERT INTO returns(id,return_number,customer_id,sales_order_id,invoice_id,status,reason,requested_by,inspected_by)
VALUES
 ('78000000-0000-0000-0000-000000000001','DM-RET-0001','65000000-0000-0000-0000-000000000001','70000000-0000-0000-0000-000000000001','74000000-0000-0000-0000-000000000001','APPROVED','Synthetic product condition return','50000000-0000-0000-0000-000000000009','50000000-0000-0000-0000-000000000006'),
 ('78000000-0000-0000-0000-000000000002','DM-RET-0002','65000000-0000-0000-0000-000000000002','70000000-0000-0000-0000-000000000002','74000000-0000-0000-0000-000000000002','APPROVED','Synthetic packaging damage return','50000000-0000-0000-0000-000000000009','50000000-0000-0000-0000-000000000007')
ON CONFLICT (return_number) DO NOTHING;

INSERT INTO return_items(id,return_id,product_id,sales_order_item_id,quantity,disposition,restock_warehouse_id)
VALUES
 ('79000000-0000-0000-0000-000000000001','78000000-0000-0000-0000-000000000001','63000000-0000-0000-0000-000000000001','71000000-0000-0000-0000-000000000001',1,'RESTOCKABLE','62000000-0000-0000-0000-000000000001'),
 ('79000000-0000-0000-0000-000000000002','78000000-0000-0000-0000-000000000002','63000000-0000-0000-0000-000000000002','71000000-0000-0000-0000-000000000002',1,'DAMAGED','62000000-0000-0000-0000-000000000002')
ON CONFLICT (id) DO NOTHING;

INSERT INTO sales_return_custody(return_item_id,warehouse_id,disposition,quantity,original_value,received_by)
VALUES
 ('79000000-0000-0000-0000-000000000001','62000000-0000-0000-0000-000000000001','RESTOCKABLE',1,47,(SELECT id FROM users WHERE email='demo.warehouse.cairo@distribumind.test')),
 ('79000000-0000-0000-0000-000000000002','62000000-0000-0000-0000-000000000002','DAMAGED',1,54,(SELECT id FROM users WHERE email='demo.warehouse.giza@distribumind.test'))
ON CONFLICT (return_item_id) DO NOTHING;

INSERT INTO credit_notes(credit_note_number,invoice_id,return_id,amount,status,created_at)
VALUES
 ('DM-CN-0001','74000000-0000-0000-0000-000000000001','78000000-0000-0000-0000-000000000001',47,'APPROVED',now()-interval '12 days'),
 ('DM-CN-0002','74000000-0000-0000-0000-000000000002','78000000-0000-0000-0000-000000000002',54,'APPROVED',now()-interval '8 days')
ON CONFLICT (credit_note_number) DO NOTHING;

INSERT INTO delivery_plans(id,plan_number,planned_date,vehicle_id,driver_user_id,status,delivery_cost,created_at,dispatched_at,completed_at)
SELECT ('7A000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       'DM-DP-'||lpad(i::text,4,'0'),
       current_date-70+(i*5),
       ('69000000-0000-0000-0000-'||lpad(((i-1)%3+1)::text,12,'0'))::uuid,
       (SELECT id FROM users WHERE email='demo.driver@distribumind.test'),
       CASE WHEN i<=8 THEN 'COMPLETED' ELSE 'ASSIGNED' END,
       350+(i*25),
       now(),
       CASE WHEN i<=8 THEN (current_date-70+(i*5))::timestamp ELSE NULL END,
       CASE WHEN i<=8 THEN (current_date-70+(i*5))::timestamp ELSE NULL END
FROM generate_series(1,12) i
ON CONFLICT (plan_number) DO NOTHING;

INSERT INTO delivery_stops(id,plan_id,sales_order_id,fulfilment_id,stop_sequence,address_snapshot,status,delivered_at)
SELECT ('7B000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('7A000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('70000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       ('72000000-0000-0000-0000-'||lpad(i::text,12,'0'))::uuid,
       1,
       'Synthetic customer delivery address',
       CASE WHEN i<=8 THEN 'DELIVERED' ELSE 'PENDING' END,
       CASE WHEN i<=8 THEN (current_date-70+(i*5))::timestamp ELSE NULL END
FROM generate_series(1,12) i
ON CONFLICT (plan_id,stop_sequence) DO NOTHING;

INSERT INTO scenarios(id,name,scenario_type,baseline_period,snapshot_at,inputs_json,status,formula_version,assumptions,limitations,created_by)
VALUES (
 '7C000000-0000-0000-0000-000000000001',
 'Academic Vehicle Capacity Review',
 'ADD_VEHICLES',
 '2026-01-01/2026-12-31',
 now(),
 '{"vehicleCount":2,"monthlyCost":18000,"capacityPerVehicle":3500}'::jsonb,
 'CALCULATED',
 '1.0.0',
 '["Synthetic scenario assumptions are illustrative."]'::jsonb,
 '["Scenario output is not an operational commitment."]'::jsonb,
 '50000000-0000-0000-0000-000000000003'
) ON CONFLICT (id) DO NOTHING;

INSERT INTO scenario_results(id,scenario_id,metric_name,baseline_value,scenario_value,absolute_delta,percentage_delta,unit)
VALUES (
 '7D000000-0000-0000-0000-000000000001',
 '7C000000-0000-0000-0000-000000000001',
 'Monthly distribution capacity',
 10500,
 17500,
 7000,
 66.67,
 'kg'
) ON CONFLICT (id) DO NOTHING;

INSERT INTO invoice_documents(invoice_id,snapshot)
SELECT i.id,
       invoice_document_snapshot(
           i.id,
           jsonb_build_object(
               'name','Example Distribution Company (Synthetic Demo)',
               'address','Synthetic business address, Cairo',
               'taxNumber','SYNTHETIC-DEMO'
           ),
           c.payment_terms_days,
           false
       )
FROM invoices i
JOIN customers c ON c.id=i.customer_id
WHERE i.status IN ('ISSUED','UNPAID','PARTIALLY_PAID','PAID','OVERDUE')
ON CONFLICT (invoice_id) DO NOTHING;

INSERT INTO system_settings(key,value,description)
VALUES (
 'academic_demo_dataset_v1',
 'Egyptian wholesale and distribution synthetic dataset',
 'Persistent academic demo fixture marker; never reset existing data automatically'
) ON CONFLICT (key) DO NOTHING;
\endif
COMMIT;
