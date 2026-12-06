package com.distribumind.shared.integration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers(disabledWithoutDocker = true)
class V12MigrationPostgresTest {
    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void appliesAfterV11PreservesLegacyRowsAndSettingsAndProtectsNewMovements() {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .target(MigrationVersion.fromVersion("11"))
                .load()
                .migrate();

        JdbcTemplate jdbc = jdbcTemplate();
        UUID unitId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID warehouseId = UUID.randomUUID();
        UUID balanceId = UUID.randomUUID();
        UUID orphanUserId = UUID.randomUUID();

        jdbc.update("INSERT INTO units(id, code, name) VALUES (?, ?, 'Each')",
                unitId, "U-" + unitId.toString().substring(0, 8));
        jdbc.update("INSERT INTO categories(id, name) VALUES (?, 'Legacy category')", categoryId);
        jdbc.update("""
                INSERT INTO products(id, name, sku, category_id, unit_id)
                VALUES (?, 'Legacy product', ?, ?, ?)
                """, productId, "S-" + productId.toString().substring(0, 8), categoryId, unitId);
        jdbc.update("""
                INSERT INTO warehouses(id, code, name, address, created_at, updated_at)
                VALUES (?, ?, 'Legacy warehouse', 'Address', now(), now())
                """, warehouseId, "W-" + warehouseId.toString().substring(0, 8));
        jdbc.update("""
                INSERT INTO stock_balances(
                    id, product_id, warehouse_id, quantity, updated_at, avg_cost
                )
                VALUES (?, ?, ?, 9.000, now(), 4.2500)
                """, balanceId, productId, warehouseId);
        jdbc.update("""
                INSERT INTO stock_movements(
                    id, product_id, warehouse_id, movement_type, quantity_delta,
                    reference_type, created_by
                )
                VALUES (?, ?, ?, 'ADJUSTMENT_IN', 1, 'LEGACY', ?)
                """, UUID.randomUUID(), productId, warehouseId, orphanUserId);
        jdbc.update("""
                INSERT INTO system_settings(key, value)
                VALUES ('reservation_enabled', 'false')
                """);

        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();

        assertEquals(new BigDecimal("9.000"), jdbc.queryForObject(
                "SELECT quantity FROM stock_balances WHERE id = ?", BigDecimal.class, balanceId));
        assertEquals(new BigDecimal("4.2500"), jdbc.queryForObject(
                "SELECT avg_cost FROM stock_balances WHERE id = ?", BigDecimal.class, balanceId));
        assertEquals(true, jdbc.queryForObject(
                "SELECT avg_cost_known FROM stock_balances WHERE id = ?", Boolean.class, balanceId));
        assertEquals(new BigDecimal("0.000"), jdbc.queryForObject(
                "SELECT reserved_qty FROM stock_balances WHERE id = ?", BigDecimal.class, balanceId));
        assertEquals("false", jdbc.queryForObject(
                "SELECT value FROM system_settings WHERE key = 'reservation_enabled'", String.class));
        assertEquals("false", jdbc.queryForObject(
                "SELECT value FROM system_settings WHERE key = 'allow_vehicle_overload_override'",
                String.class));
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM stock_movements WHERE created_by = ?",
                Integer.class,
                orphanUserId));
        assertEquals(false, jdbc.queryForObject("""
                SELECT convalidated FROM pg_constraint
                WHERE conname = 'fk_stock_movements_created_by'
                """, Boolean.class));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM flyway_schema_history
                WHERE version = '12' AND success
                """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema = current_schema()
                  AND table_name = 'document_sequences'
                """, Integer.class));
    }

    private JdbcTemplate jdbcTemplate() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()
        );
        dataSource.setDriverClassName("org.postgresql.Driver");
        return new JdbcTemplate(dataSource);
    }
}
