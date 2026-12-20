package com.distribumind.shared.integration;

import org.junit.jupiter.api.extension.RegisterExtension;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class V23UpgradePostgresTest {
    @RegisterExtension static final DisposablePostgres postgres = new DisposablePostgres("postgres:16-alpine");

    @Test
    void preservesExistingRecordsAndBalancesThroughV24AndCurrentMigrations() {
        flyway().target(MigrationVersion.fromVersion("23")).load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()));
        seed(jdbc);
        var before = snapshot(jdbc);

        flyway().target(MigrationVersion.fromVersion("24")).load().migrate();
        assertEquals(before, snapshot(jdbc));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM assistant_conversations", Integer.class));

        flyway().load().migrate();
        assertEquals(before, snapshot(jdbc));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM roles WHERE name='DELIVERY_COORDINATOR'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM roles WHERE name='SUPER_ADMIN'", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM users WHERE activation_pending", Integer.class));
        assertEquals(0, jdbc.queryForObject("""
                SELECT count(*) FROM invoices i LEFT JOIN invoice_documents d ON i.id=d.invoice_id
                WHERE i.status IN ('ISSUED','UNPAID','PARTIALLY_PAID','PAID','OVERDUE')
                  AND (d.invoice_id IS NULL OR (d.snapshot->>'total')::numeric<>i.total_amount
                  OR NOT (d.snapshot->>'legacy')::boolean)
                """, Integer.class));
        assertEquals(0, jdbc.queryForObject("""
                SELECT count(*) FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE r.name='DELIVERY_COORDINATOR'
                """, Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM products WHERE dispatch_dimensions_verified", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM vehicles WHERE volume_capacity_m3 IS NOT NULL", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM delivery_stops WHERE load_volume_m3 IS NOT NULL", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM delivery_stops WHERE sales_shipment_id IS NOT NULL", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM returns WHERE inspected_by IS NOT NULL", Integer.class));
        assertTrue(flyway().load().validateWithResult().validationSuccessful);
    }

    private FluentConfiguration flyway() {
        return Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration");
    }

    private Map<String, String> snapshot(JdbcTemplate jdbc) {
        var snapshot = new LinkedHashMap<String, String>();
        var tables = jdbc.queryForList("""
                SELECT tablename FROM pg_tables WHERE schemaname=current_schema()
                  AND tablename NOT IN ('flyway_schema_history','inventory_operations','transfer_custody','transfer_events',
                      'transfer_event_lines','transfer_discrepancies','assistant_conversations','assistant_messages',
                      'receipt_corrections','receipt_correction_events','receipt_compensations','receipt_rejected_custody',
                      'receipt_rejection_dispositions','procurement_reconciliation_plans','procurement_replacement_links',
                      'assistant_requests','assistant_usage_events','registration_rate_windows','operation_reviews','warehouse_assignments','receiving_plans','receiving_allocations',
                      'sales_credit_exception_requests','sales_commercial_commitments','sales_shipments','sales_shipment_items',
                      'sales_remainder_closures','sales_ar_settlements','sales_customer_credits','sales_ar_corrections','sales_return_custody',
                      'notification_dispatches','stock_notification_state','invoice_documents')
                ORDER BY tablename
                """, String.class);
        for (String table : tables) {
            if (!table.matches("[a-z_]+")) throw new IllegalStateException("Unexpected fixture table");
            String predicate = table.equals("roles") ? " WHERE t.name NOT IN ('DELIVERY_COORDINATOR','SUPER_ADMIN')" : "";
            String row = switch(table) {
                case "users" -> "(to_jsonb(t) - 'activation_pending')";
                case "notifications" -> "(to_jsonb(t) - ARRAY['title','priority','dispatch_id'])";
                case "scenarios" -> "(to_jsonb(t) - 'ai_summary_source')";
                case "warehouses" -> "(to_jsonb(t) - 'operational_active')";
                case "purchase_orders" -> "(to_jsonb(t) - 'prepared_by')";
                case "returns" -> "(to_jsonb(t) - ARRAY['requested_by','inspected_by'])";
                case "goods_receipt_items" -> "(to_jsonb(t) - ARRAY['received_unit_id','rejection_location','rejection_evidence'])";
                case "goods_receipts" -> "(to_jsonb(t) - 'receiving_plan_id')";
                case "products" -> "(to_jsonb(t) - 'dispatch_dimensions_verified')";
                case "vehicles" -> "(to_jsonb(t) - 'volume_capacity_m3')";
                case "delivery_stops" -> "(to_jsonb(t) - ARRAY['load_volume_m3','sales_shipment_id'])";
                case "stock_balances" -> "(to_jsonb(t) - ARRAY['valuation_state','known_value','valuation_cutoff'])";
                case "stock_movements" -> "(to_jsonb(t) - 'operation_id')";
                case "fulfilment_items" -> "(to_jsonb(t) - 'inventory_operation_id')";
                case "fulfilments" -> "(to_jsonb(t) - ARRAY['source_version','requested_version'])";
                case "stock_transfers" -> "(to_jsonb(t) - ARRAY['b2_revision','release_review_id','closed_at'])";
                default -> "to_jsonb(t)";
            };
            snapshot.put(table, jdbc.queryForObject(
                    "SELECT coalesce(jsonb_agg(" + row + " ORDER BY " + row + "::text)::text,'[]') FROM " + table + " t" + predicate,
                    String.class));
        }
        return snapshot;
    }

    private void seed(JdbcTemplate jdbc) {
        UUID user = id(jdbc, "INSERT INTO users(full_name,email,password_hash) VALUES ('Fixture','migration@example.test','fixture') RETURNING id");
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE name='DELIVERY'", user);
        UUID unit = id(jdbc, "INSERT INTO units(code,name) VALUES ('U23','Fixture unit') RETURNING id");
        UUID category = id(jdbc, "INSERT INTO categories(name) VALUES ('Fixture category') RETURNING id");
        UUID product = id(jdbc, "INSERT INTO products(sku,name,category_id,unit_id) VALUES ('P23','Fixture product',?,?) RETURNING id", category, unit);
        UUID warehouse = id(jdbc, """
                INSERT INTO warehouses(id,code,name,address,created_at,updated_at)
                VALUES (gen_random_uuid(),'W23','Fixture warehouse','Fixture address',now(),now()) RETURNING id
                """);
        UUID supplier = id(jdbc, "INSERT INTO suppliers(name) VALUES ('Fixture supplier') RETURNING id");
        UUID customer = id(jdbc, "INSERT INTO customers(code,name,sales_rep_id) VALUES ('C23','Fixture customer',?) RETURNING id", user);
        jdbc.update("""
                INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,updated_at,avg_cost,avg_cost_known,reserved_qty)
                VALUES (gen_random_uuid(),?,?,11,now(),3.5,true,2)
                """, product, warehouse);
        jdbc.update("""
                INSERT INTO stock_movements(id,product_id,warehouse_id,movement_type,quantity_delta,reference_type,reason,created_by)
                VALUES (gen_random_uuid(),?,?,'ADJUSTMENT_IN',11,'ADJUSTMENT','Sanitized fixture',?)
                """, product, warehouse, user);
        UUID purchase = id(jdbc, """
                INSERT INTO purchase_orders(po_number,supplier_id,order_date,status,subtotal)
                VALUES ('PO23',?,DATE '2026-01-01','APPROVED',35) RETURNING id
                """, supplier);
        jdbc.update("""
                INSERT INTO goods_receipts(id,receipt_number,purchase_order_id,received_date,warehouse_id,status,created_at,updated_at)
                VALUES (gen_random_uuid(),'GR23',?,DATE '2026-01-01',?,'POSTED',now(),now())
                """, purchase, warehouse);
        UUID sale = id(jdbc, """
                INSERT INTO sales_orders(order_number,customer_id,sales_rep_id,warehouse_id,order_date,status,subtotal,total_amount)
                VALUES ('S23',?,?,?,DATE '2026-01-01','FULFILLED',75,75) RETURNING id
                """, customer, user, warehouse);
        UUID invoice = id(jdbc, """
                INSERT INTO invoices(invoice_number,customer_id,sales_order_id,issue_date,due_date,status,total_amount,amount_paid)
                VALUES ('I23',?,?,DATE '2026-01-01',DATE '2026-02-01','PARTIALLY_PAID',75,25) RETURNING id
                """, customer, sale);
        UUID line = id(jdbc, """
                INSERT INTO sales_order_items(sales_order_id,product_id,quantity,unit_price,line_total,
                    fulfilled_qty,invoiced_qty,returned_qty)
                VALUES (?,?,3,25,75,3,3,1) RETURNING id
                """, sale, product);
        UUID issue = id(jdbc, """
                INSERT INTO fulfilments(fulfilment_number,sales_order_id,warehouse_id,status,fulfilled_at)
                VALUES ('FUL23',?,?,'POSTED',now()) RETURNING id
                """, sale, warehouse);
        UUID issuedLine = id(jdbc, """
                INSERT INTO fulfilment_items(fulfilment_id,sales_order_item_id,product_id,quantity,unit_cost,fulfilled_before)
                VALUES (?,?,?,3,3.5,0) RETURNING id
                """, issue, line, product);
        UUID returned = id(jdbc, """
                INSERT INTO returns(return_number,customer_id,sales_order_id,invoice_id,status)
                VALUES ('RET23',?,?,?,'RECEIVED') RETURNING id
                """, customer, sale, invoice);
        jdbc.update("""
                INSERT INTO return_items(return_id,product_id,sales_order_item_id,fulfilment_item_id,quantity,
                    disposition,restock_warehouse_id) VALUES (?,?,?,?,1,'RESTOCKABLE',?)
                """, returned, product, line, issuedLine, warehouse);
        UUID destination = id(jdbc, """
                INSERT INTO warehouses(id,code,name,address,created_at,updated_at)
                VALUES (gen_random_uuid(),'W23B','Fixture destination','Fixture address',now(),now()) RETURNING id
                """);
        jdbc.update("""
                INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,updated_at,avg_cost,avg_cost_known)
                VALUES (gen_random_uuid(),?,?,4,now(),0,false)
                """, product, destination);
        UUID transfer = id(jdbc, """
                INSERT INTO stock_transfers(id,source_warehouse_id,destination_warehouse_id,status)
                VALUES (gen_random_uuid(),?,?,'IN_TRANSIT') RETURNING id
                """, warehouse, destination);
        jdbc.update("""
                INSERT INTO stock_transfer_items(id,transfer_id,product_id,quantity)
                VALUES (gen_random_uuid(),?,?,2)
                """, transfer, product);
        jdbc.update("""
                INSERT INTO stock_movements(id,product_id,warehouse_id,movement_type,quantity_delta,reference_type,
                    reference_id,unit_cost,created_by)
                VALUES (gen_random_uuid(),?,?,'TRANSFER_OUT',-2,'STOCK_TRANSFER',?,3.5,?)
                """, product, warehouse, transfer, user);
        UUID payment = id(jdbc, """
                INSERT INTO payments(payment_number,customer_id,payment_date,amount)
                VALUES ('PAY23',?,DATE '2026-01-10',25) RETURNING id
                """, customer);
        jdbc.update("INSERT INTO payment_allocations(payment_id,invoice_id,allocated_amount) VALUES (?,?,25)", payment, invoice);
        UUID vehicle = id(jdbc, "INSERT INTO vehicles(registration_number,capacity,capacity_unit) VALUES ('V23',250,'KG') RETURNING id");
        UUID plan = id(jdbc, """
                INSERT INTO delivery_plans(plan_number,planned_date,vehicle_id,driver_user_id,status)
                VALUES ('D23',DATE '2026-01-02',?,?,'DISPATCHED') RETURNING id
                """, vehicle, user);
        jdbc.update("INSERT INTO delivery_stops(plan_id,sales_order_id,stop_sequence,address_snapshot) VALUES (?,?,1,'Fixture address')", plan, sale);
        UUID scenario = id(jdbc, """
                INSERT INTO scenarios(name,scenario_type,baseline_period,inputs_json,created_by,formula_version,status)
                VALUES ('Fixture scenario','ADD_VEHICLES','2026-01-01/2026-01-31','{}',?,'1.0.0','RUN') RETURNING id
                """, user);
        jdbc.update("INSERT INTO scenario_results(scenario_id,metric_name,baseline_value,scenario_value,unit) VALUES (?,'Capacity',250,500,'kg')", scenario);
    }

    private UUID id(JdbcTemplate jdbc, String sql, Object... args) {
        return jdbc.queryForObject(sql, UUID.class, args);
    }
}
