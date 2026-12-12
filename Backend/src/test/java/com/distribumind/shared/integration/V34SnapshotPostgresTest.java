package com.distribumind.shared.integration;

import org.junit.jupiter.api.extension.RegisterExtension;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfSystemProperty(named = "b1.snapshot", matches = ".+")
class V34SnapshotPostgresTest {
    @RegisterExtension static final DisposablePostgres postgres = new DisposablePostgres("postgres:16");

    @Test
    void retainedConfiguredV33UpgradePreservesOriginalColumnsAndHoldsOpening() throws Exception {
        Path archive = Path.of(System.getProperty("b1.snapshot")).toAbsolutePath();
        Path b0Evidence = Path.of(System.getProperty("b1.baseline")).toAbsolutePath();
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(archive));
        assertEquals("80d376dba85c3611b60000af2362ade5c04126e9f5298edafa9975a212678f53",
                HexFormat.of().formatHex(digest));
        postgres.restore(archive);
        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()));
        var flyway = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").target("34").load();
        assertEquals("33", flyway.info().current().getVersion().getVersion());
        var originals = originalColumns(jdbc);
        var before = fingerprint(jdbc, originals);
        var expected = new LinkedHashMap<String, String>();
        var mapper = new ObjectMapper();
        try (var rows = Files.lines(b0Evidence)) {
            for (String line : rows.toList()) {
                var row = mapper.readTree(line.replace("﻿", ""));
                String table = row.path("table").asText();
                if ("fingerprint".equals(row.path("section").asText()) && !table.equals("flyway_schema_history")) {
                    expected.put(table, row.path("data").path("sha256").asText());
                }
            }
        }
        assertEquals(53, expected.size());
        assertTrue(expected.equals(before), () -> "Baseline differences: " + differences(expected, before));
        assertEquals(1, flyway.migrate().migrationsExecuted);
        assertEquals("34", flyway.info().current().getVersion().getVersion());
        assertTrue(flyway.validateWithResult().validationSuccessful);
        var after = fingerprint(jdbc, originals);
        assertTrue(before.equals(after), () -> "Post-migration differences: " + differences(before, after));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM stock_balances WHERE quantity=5 AND avg_cost=12.3456
                  AND valuation_state='PENDING_OPENING' AND known_value IS NULL AND valuation_cutoff IS NULL
                """, Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM inventory_operations", Integer.class));
        assertTrue(jdbc.queryForObject("SELECT count(*)>=2 FROM warehouses", Boolean.class));
        jdbc.update("""
                INSERT INTO stock_transfers(id,source_warehouse_id,destination_warehouse_id,status,notes,posted_at,dispatched_at,received_at)
                SELECT gen_random_uuid(),(SELECT id FROM warehouses ORDER BY id LIMIT 1),
                    (SELECT id FROM warehouses ORDER BY id OFFSET 1 LIMIT 1),fixture.status,fixture.code,
                    CASE WHEN fixture.status='POSTED' THEN now() END,
                    CASE WHEN fixture.code<>'direct' THEN now() END,
                    CASE WHEN fixture.code='staged' THEN now() END
                FROM (VALUES ('POSTED','direct'),('POSTED','staged'),('IN_TRANSIT','unsupported')) fixture(status,code)
                """);
        jdbc.update("""
                INSERT INTO stock_transfers(id,source_warehouse_id,destination_warehouse_id,status,notes,dispatched_at)
                SELECT gen_random_uuid(),(SELECT id FROM warehouses ORDER BY id LIMIT 1),
                    (SELECT id FROM warehouses ORDER BY id OFFSET 1 LIMIT 1),'IN_TRANSIT','valued-no-handover',now()
                """);
        jdbc.update("""
                INSERT INTO stock_transfer_items(id,transfer_id,product_id,quantity)
                SELECT gen_random_uuid(),t.id,(SELECT id FROM products ORDER BY id LIMIT 1),2
                FROM stock_transfers t WHERE t.notes='valued-no-handover'
                """);
        jdbc.update("""
                WITH op AS (
                    INSERT INTO inventory_operations(id,source_type,source_id,source_line_id,event,product_id,
                        warehouse_id,quantity_delta,carrying_value_delta,unit_cost,cost_provenance,valuation_state,payload_hash)
                    SELECT gen_random_uuid(),'STOCK_TRANSFER',t.id,i.id,'TRANSFER_OUT',i.product_id,
                        t.source_warehouse_id,-2,-20,10,'POOL_AVERAGE','KNOWN',repeat('a',64)
                    FROM stock_transfers t JOIN stock_transfer_items i ON i.transfer_id=t.id
                    WHERE t.notes='valued-no-handover'
                    RETURNING id,source_id,product_id,warehouse_id,quantity_delta
                )
                INSERT INTO stock_movements(id,product_id,warehouse_id,movement_type,quantity_delta,reference_type,
                    reference_id,operation_id,unit_cost)
                SELECT gen_random_uuid(),product_id,warehouse_id,'TRANSFER_OUT',quantity_delta,'STOCK_TRANSFER',
                    source_id,id,10 FROM op
                """);
        var v34Columns = originalColumns(jdbc);
        var legacy = fingerprint(jdbc, v34Columns);
        var b2 = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").target("35").load();
        assertEquals(1, b2.migrate().migrationsExecuted);
        assertEquals("35", b2.info().current().getVersion().getVersion());
        var afterB2 = fingerprint(jdbc, v34Columns);
        assertTrue(legacy.equals(afterB2), () -> "V35 differences: " + differences(legacy, afterB2));
        assertEquals(4, jdbc.queryForObject("SELECT count(*) FROM stock_transfers WHERE b2_revision IS NULL", Integer.class));
        var v35Columns = originalColumns(jdbc);
        var v35 = fingerprint(jdbc, v35Columns);
        var failedMigration = new TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource()));
        String candidate;
        try (var stream = getClass().getResourceAsStream("/db/migration/V36__receipt_compensation_and_procurement_reconciliation.sql")) {
            candidate = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        assertThrows(org.springframework.dao.DataAccessException.class, () -> failedMigration.executeWithoutResult(status -> {
            jdbc.execute(candidate);
            jdbc.execute("SELECT 1/0");
        }));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM pg_tables WHERE tablename='receipt_compensations'", Integer.class));
        assertTrue(v35.equals(fingerprint(jdbc, v35Columns)), "Failed V36 attempt changed the V35 data");
        var b3 = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").target("36").load();
        assertEquals(1, b3.migrate().migrationsExecuted);
        assertEquals("36", b3.info().current().getVersion().getVersion());
        assertTrue(b3.validateWithResult().validationSuccessful);
        var afterB3 = fingerprint(jdbc, v35Columns);
        assertTrue(v35.equals(afterB3), () -> "V36 differences: " + differences(v35, afterB3));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM receipt_compensations", Integer.class));
        var custodyRepository = new com.distribumind.modules.inventory.infrastructure.persistence.repository.transfer
                .TransferCustodyRepository(jdbc, new ObjectMapper());
        var supported = jdbc.queryForObject("SELECT id FROM stock_transfers WHERE notes='valued-no-handover'", java.util.UUID.class);
        var unsupported = jdbc.queryForObject("SELECT id FROM stock_transfers WHERE notes='unsupported'", java.util.UUID.class);
        assertTrue(custodyRepository.legacyDispatchValueSupported(supported));
        assertTrue(!custodyRepository.legacyDispatchValueSupported(unsupported));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM transfer_custody", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM transfer_events", Integer.class));
    }

    private Map<String, List<String>> originalColumns(JdbcTemplate jdbc) {
        Map<String, List<String>> columns = new LinkedHashMap<>();
        jdbc.query("""
                SELECT c.table_name,c.column_name FROM information_schema.columns c
                JOIN information_schema.tables t USING (table_schema,table_name)
                WHERE c.table_schema='public' AND c.table_name<>'flyway_schema_history' AND t.table_type='BASE TABLE'
                ORDER BY c.table_name,c.ordinal_position
                """, row -> {
            columns.computeIfAbsent(row.getString(1), key -> new java.util.ArrayList<>()).add(row.getString(2));
        });
        return columns;
    }

    private Map<String, String> fingerprint(JdbcTemplate jdbc, Map<String, List<String>> originals) {
        var transaction = new TransactionTemplate(new DataSourceTransactionManager(
                java.util.Objects.requireNonNull(jdbc.getDataSource())));
        transaction.setReadOnly(true);
        return transaction.execute(status -> {
            jdbc.execute("SET LOCAL TIME ZONE 'UTC'");
            return originalHashes(jdbc, originals);
        });
    }

    private static List<String> differences(Map<String, String> expected, Map<String, String> actual) {
        var tables = new java.util.TreeSet<>(expected.keySet());
        tables.addAll(actual.keySet());
        return tables.stream().filter(table -> !java.util.Objects.equals(expected.get(table), actual.get(table))).toList();
    }

    private Map<String, String> originalHashes(JdbcTemplate jdbc, Map<String, List<String>> originals) {
        var result = new LinkedHashMap<String, String>();
        originals.forEach((table, columns) -> {
            if (!table.matches("[a-z_][a-z0-9_]*")
                    || columns.stream().anyMatch(column -> !column.matches("[a-z_][a-z0-9_]*"))) {
                throw new IllegalArgumentException("Unexpected fixture identifier");
            }
            var projection = String.join(",", columns);
            result.put(table, jdbc.queryForObject("""
                    SELECT encode(sha256(convert_to(coalesce(string_agg(row_text,chr(10)
                        ORDER BY row_text COLLATE "C"),''),'UTF8')),'hex')
                    FROM (SELECT to_jsonb(t)::text AS row_text FROM (SELECT %s FROM public.%s) t) rows
                    """.formatted(projection, table), String.class));
        });
        return result;
    }
}
