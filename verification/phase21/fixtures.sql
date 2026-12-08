UPDATE users SET full_name='ERP verification account' WHERE email LIKE 'phase21-%@example.test';
DELETE FROM user_roles WHERE user_id IN (SELECT id FROM users WHERE email LIKE 'phase21-%@example.test');
INSERT INTO user_roles(user_id,role_id)
SELECT u.id,r.id FROM users u JOIN roles r
  ON u.email='phase21-' || lower(r.name) || '@example.test'
  OR (u.email='phase21-peer@example.test' AND r.name='DELIVERY')
WHERE u.email LIKE 'phase21-%@example.test';

INSERT INTO units(id,code,name) VALUES ('21000000-0000-0000-0000-000000000001','P21','Verification unit');
INSERT INTO categories(id,name) VALUES ('21000000-0000-0000-0000-000000000002','Verification category');
INSERT INTO suppliers(id,name) VALUES ('21000000-0000-0000-0000-000000000003','Verification supplier');
INSERT INTO products(id,sku,name,unit_id,category_id,weight)
VALUES ('21000000-0000-0000-0000-000000000004','P21-SKU','Verification product',
        '21000000-0000-0000-0000-000000000001','21000000-0000-0000-0000-000000000002',1);
INSERT INTO warehouses(id,code,name,address,created_at,updated_at)
VALUES ('21000000-0000-0000-0000-000000000005','P21-W1','Verification warehouse','Verification warehouse address',now(),now());
INSERT INTO customers(id,code,name,address,credit_limit,sales_rep_id)
SELECT '21000000-0000-0000-0000-000000000006','P21-C1','Verification customer','Verification stop address',5000,id
FROM users WHERE email='phase21-sales_rep@example.test';
INSERT INTO customers(id,code,name) VALUES ('21000000-0000-0000-0000-000000000007','P21-C2','Verification customer');
INSERT INTO sales_orders(id,order_number,customer_id,warehouse_id,order_date,status,total_amount)
VALUES ('21000000-0000-0000-0000-000000000008','P21-S1','21000000-0000-0000-0000-000000000006',
        '21000000-0000-0000-0000-000000000005',DATE '2026-01-05','FULFILLED',2450);
INSERT INTO invoices(id,invoice_number,customer_id,sales_order_id,issue_date,due_date,total_amount,status)
VALUES ('21000000-0000-0000-0000-000000000009','P21-I1','21000000-0000-0000-0000-000000000006',
        '21000000-0000-0000-0000-000000000008',DATE '2026-01-05',DATE '2026-02-05',2450,'ISSUED');
INSERT INTO invoices(id,invoice_number,customer_id,issue_date,due_date,total_amount,status)
VALUES ('21000000-0000-0000-0000-000000000010','P21-I2','21000000-0000-0000-0000-000000000007',
        DATE '2026-01-06',DATE '2026-02-06',50,'ISSUED');
INSERT INTO invoice_items(invoice_id,product_id,quantity,unit_price,line_total)
VALUES ('21000000-0000-0000-0000-000000000009','21000000-0000-0000-0000-000000000004',10,245,2450);
INSERT INTO vehicles(id,registration_number,capacity,capacity_unit)
VALUES ('21000000-0000-0000-0000-000000000011','P21-VEH',1000,'KG');
INSERT INTO delivery_plans(id,plan_number,planned_date,vehicle_id,driver_user_id,status)
SELECT '21000000-0000-0000-0000-000000000012','P21-D1',DATE '2026-01-06',
       '21000000-0000-0000-0000-000000000011',id,'DISPATCHED'
FROM users WHERE email='phase21-delivery@example.test';
INSERT INTO delivery_plans(id,plan_number,planned_date,vehicle_id,driver_user_id,status)
SELECT '21000000-0000-0000-0000-000000000013','P21-D2',DATE '2026-01-07',
       '21000000-0000-0000-0000-000000000011',id,'DISPATCHED'
FROM users WHERE email='phase21-peer@example.test';
INSERT INTO delivery_stops(id,plan_id,sales_order_id,stop_sequence,address_snapshot,load_weight_kg)
VALUES ('21000000-0000-0000-0000-000000000014','21000000-0000-0000-0000-000000000012',
        '21000000-0000-0000-0000-000000000008',1,'Verification stop address',100);
