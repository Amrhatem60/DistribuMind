package com.distribumind.modules.inventory;
import com.distribumind.shared.integration.WarehouseFixture;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.application.service.CurrentUserService;
import com.distribumind.modules.inventory.application.service.AdjustmentReviewService;
import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.AdjustmentDirection;
import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.AdjustmentRequest;
import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.modules.inventory.application.service.InventoryService;
import com.distribumind.modules.inventory.application.service.transfer.StockTransferService;
import com.distribumind.modules.inventory.presentation.dto.transfer.StockTransferDtos.CreateRequest;
import com.distribumind.modules.inventory.presentation.dto.transfer.StockTransferDtos.ItemRequest;
import com.distribumind.modules.inventory.infrastructure.persistence.repository.InventoryBalanceRepository;
import com.distribumind.modules.sales.application.service.SalesOrderReservationService;
import com.distribumind.modules.warehouses.application.service.WarehouseService;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.settings.SystemSettingsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({com.distribumind.modules.warehouses.application.service.WarehouseAccess.class,
        com.distribumind.shared.approval.IndependentApproval.class,
        com.fasterxml.jackson.databind.ObjectMapper.class,

        InventoryService.class,
        AdjustmentReviewService.class,
        AuditService.class,
        StockTransferService.class,
        SalesOrderReservationService.class,
        WarehouseService.class,
        CurrentUserService.class,
        SystemSettingsService.class
})
@Testcontainers(disabledWithoutDocker = true)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class InventoryPostgresIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private InventoryService inventory;

    @Autowired
    private AdjustmentReviewService adjustmentReviews;

    @Autowired
    private StockTransferService transfers;

    @Autowired
    private SalesOrderReservationService reservations;

    @Autowired
    private InventoryBalanceRepository balances;

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void reservesAndReleasesStockAgainstTheOrderLineAndAvailableBalance() {
        Fixture fixture = fixture(new BigDecimal("10.000"), BigDecimal.ZERO, false);

        assertTrue(reservations.reserveOrderItem(fixture.orderItemId(), new BigDecimal("6.000")));
        assertBalance(fixture, "10.000", "6.000", "4.000");
        assertEquals(new BigDecimal("6.000"), jdbc.queryForObject(
                "SELECT reserved_qty FROM sales_order_items WHERE id = ?",
                BigDecimal.class,
                fixture.orderItemId()
        ));

        reservations.releaseOrderItem(fixture.orderItemId(), new BigDecimal("4.000"));
        assertBalance(fixture, "10.000", "2.000", "8.000");
        assertThrows(ConflictException.class, () ->
                reservations.releaseOrderItem(fixture.orderItemId(), new BigDecimal("3.000")));
        assertBalance(fixture, "10.000", "2.000", "8.000");
    }

    @Test
    void concurrentReservationsCannotOversellAvailableStock() throws Exception {
        Fixture fixture = fixture(new BigDecimal("10.000"), BigDecimal.ZERO, false);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> tryReserve(fixture, ready, start));
            var second = executor.submit(() -> tryReserve(fixture, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            assertNotEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertBalance(fixture, "10.000", "7.000", "3.000");
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rejectsNegativeAndInsufficientReservationsWithoutChangingBalances() {
        Fixture fixture = fixture(new BigDecimal("10.000"), BigDecimal.ZERO, false);

        assertThrows(ConflictException.class, () -> inventory.reserveStock(
                fixture.productId(), fixture.warehouseId(), new BigDecimal("-1.000")
        ));
        assertThrows(ConflictException.class, () -> inventory.reserveStock(
                fixture.productId(), fixture.warehouseId(), new BigDecimal("11.000")
        ));
        assertThrows(ConflictException.class, () -> reservations.reserveOrderItem(
                fixture.orderItemId(), new BigDecimal("21.000")
        ));
        assertBalance(fixture, "10.000", "0.000", "10.000");
    }

    @Test
    void disabledReservationSettingLeavesOrderAndStockUnreserved() {
        Fixture fixture = fixture(new BigDecimal("10.000"), BigDecimal.ZERO, false);
        jdbc.update("""
                UPDATE system_settings SET value = 'false'
                WHERE key = 'reservation_enabled'
                """);

        try {
            assertThrows(ConflictException.class, () -> inventory.reserveStock(
                    fixture.productId(), fixture.warehouseId(), BigDecimal.ZERO
            ));
            assertFalse(reservations.reserveOrderItem(
                    fixture.orderItemId(), new BigDecimal("2.000")
            ));
            assertBalance(fixture, "10.000", "0.000", "10.000");
            assertEquals(new BigDecimal("0.000"), jdbc.queryForObject(
                    "SELECT reserved_qty FROM sales_order_items WHERE id = ?",
                    BigDecimal.class,
                    fixture.orderItemId()
            ));
        } finally {
            jdbc.update("""
                    UPDATE system_settings SET value = 'true'
                    WHERE key = 'reservation_enabled'
                    """);
        }
    }

    @Test
    void goodsReceiptsRecalculateWeightedAverageAndPersistMovementCostAndActor() {
        Fixture fixture = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        UUID userId = UUID.randomUUID();
        String email = "inventory-" + UUID.randomUUID() + "@example.test";
        jdbc.update("""
                INSERT INTO users(id, full_name, email, password_hash)
                VALUES (?, 'Inventory User', ?, 'test-hash')
                """, userId, email);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(email, "ignored", List.of())
        );

        inventory.recordGoodsReceipt(
                UUID.randomUUID(),
                fixture.warehouseId(),
                List.of(new InventoryService.ReceiptStockLine(
                        fixture.productId(), new BigDecimal("2.000"), new BigDecimal("10.0000")
                ))
        );
        inventory.recordGoodsReceipt(
                UUID.randomUUID(),
                fixture.warehouseId(),
                List.of(new InventoryService.ReceiptStockLine(
                        fixture.productId(), new BigDecimal("1.000"), new BigDecimal("11.0000")
                ))
        );

        assertBalance(fixture, "3.000", "0.000", "3.000");
        assertEquals(new BigDecimal("10.3333"), jdbc.queryForObject(
                "SELECT avg_cost FROM stock_balances WHERE product_id = ? AND warehouse_id = ?",
                BigDecimal.class,
                fixture.productId(),
                fixture.warehouseId()
        ));
        assertEquals(2, jdbc.queryForObject(
                "SELECT count(*) FROM stock_movements WHERE product_id = ? AND warehouse_id = ? AND unit_cost IS NOT NULL AND created_by = ?",
                Integer.class,
                fixture.productId(),
                fixture.warehouseId(),
                userId
        ));
    }

    @Test
    void receiptDoesNotInventCostForExistingUncostedStock() {
        Fixture fixture = fixture(new BigDecimal("5.000"), BigDecimal.ZERO, false);

        inventory.recordGoodsReceipt(
                UUID.randomUUID(),
                fixture.warehouseId(),
                List.of(new InventoryService.ReceiptStockLine(
                        fixture.productId(), new BigDecimal("2.000"), new BigDecimal("10.0000")
                ))
        );

        assertBalance(fixture, "7.000", "0.000", "7.000");
        assertEquals(new BigDecimal("0.0000"), jdbc.queryForObject(
                "SELECT avg_cost FROM stock_balances WHERE product_id = ? AND warehouse_id = ?",
                BigDecimal.class,
                fixture.productId(),
                fixture.warehouseId()
        ));
        assertEquals(false, jdbc.queryForObject(
                "SELECT avg_cost_known FROM stock_balances WHERE product_id = ? AND warehouse_id = ?",
                Boolean.class,
                fixture.productId(),
                fixture.warehouseId()
        ));
    }

    @Test
    void transferCarriesKnownMovementCostWithoutReaveragingExistingDestination() {
        Fixture fixture = fixture(new BigDecimal("5.000"), new BigDecimal("12.0000"), true);
        UUID destinationId = createWarehouse();
        jdbc.update("""
                INSERT INTO stock_balances(
                    id, product_id, warehouse_id, quantity, updated_at,
                    avg_cost, avg_cost_known, reserved_qty
                )
                VALUES (?, ?, ?, 2.000, now(), 7.0000, true, 0)
                """, UUID.randomUUID(), fixture.productId(), destinationId);

        inventory.recordTransfer(
                UUID.randomUUID(),
                fixture.warehouseId(),
                destinationId,
                List.of(new InventoryService.TransferStockLine(
                        fixture.productId(), new BigDecimal("1.000")
                ))
        );

        assertEquals(new BigDecimal("7.0000"), jdbc.queryForObject(
                "SELECT avg_cost FROM stock_balances WHERE warehouse_id = ? AND product_id = ?",
                BigDecimal.class,
                destinationId,
                fixture.productId()
        ));
        assertEquals(2, jdbc.queryForObject(
                "SELECT count(*) FROM stock_movements WHERE reference_type = 'STOCK_TRANSFER' AND unit_cost = 12.0000 AND product_id = ?",
                Integer.class, fixture.productId()
        ));
    }

    @Test
    void stagedTransferMovesOnlyOneWarehouseAtEachStepAndRejectsRetries() {
        Fixture fixture = fixture(new BigDecimal("5.000"), new BigDecimal("12.0000"), true);
        UUID destination = createWarehouse();
        String staff="staff@transfer.test", manager="manager@transfer.test";
        var member=WarehouseFixture.account(jdbc,staff,"WAREHOUSE");
        var supervisor=WarehouseFixture.account(jdbc,manager,"WAREHOUSE");
        WarehouseFixture.term(jdbc,fixture.warehouseId(),supervisor,true);
        WarehouseFixture.term(jdbc,destination,supervisor,true);
        WarehouseFixture.term(jdbc,fixture.warehouseId(),member,false);
        WarehouseFixture.login(staff,"WAREHOUSE");
        UUID transferId = transfers.create(new CreateRequest(fixture.warehouseId(), destination,
                List.of(new ItemRequest(fixture.productId(), new BigDecimal("2.000"))), null)).id();

        assertTrue(transfers.get(transferId).allowedActions().isEmpty());
        assertThrows(NotFoundException.class, () -> transfers.dispatch(transferId));
        assertThrows(ConflictException.class, () -> transfers.post(transferId));
        String peer = "peer@transfer.test";
        WarehouseFixture.account(jdbc, peer, "WAREHOUSE", "FINANCE");
        WarehouseFixture.login(peer, "WAREHOUSE", "FINANCE");
        assertTrue(transfers.list().isEmpty());
        assertThrows(NotFoundException.class, () -> transfers.get(transferId));

        WarehouseFixture.login(manager,"WAREHOUSE");
        assertEquals(List.of("dispatch","cancel"), transfers.get(transferId).allowedActions());
        assertThrows(ConflictException.class, () -> transfers.receive(transferId));
        assertEquals("IN_TRANSIT", transfers.dispatch(transferId).status());
        assertBalance(fixture, "3.000", "0.000", "3.000");
        assertTrue(inventory.balances(fixture.productId(), destination).isEmpty());
        assertThrows(ConflictException.class, () -> transfers.dispatch(transferId));
        assertThrows(ConflictException.class, () -> transfers.cancel(transferId));

        assertEquals("POSTED", transfers.receive(transferId).status());
        assertEquals(new BigDecimal("2.000"), inventory.balances(fixture.productId(), destination).get(0).quantity());
        assertThrows(ConflictException.class, () -> transfers.receive(transferId));
        assertBalance(fixture, "3.000", "0.000", "3.000");
    }

    @Test
    void adjustmentReviewRequiresAnIndependentPrimaryAndCanExecuteOnlyOnce() throws Exception {
        var fixture = fixture(new BigDecimal("5.000"), BigDecimal.ZERO, false);
        String requester = "requester@adjustment.test";
        String primary = "primary@adjustment.test";
        UUID member = WarehouseFixture.account(jdbc, requester, "WAREHOUSE");
        UUID supervisor = WarehouseFixture.account(jdbc, primary, "WAREHOUSE");
        WarehouseFixture.term(jdbc, fixture.warehouseId(), supervisor, true);
        WarehouseFixture.term(jdbc, fixture.warehouseId(), member, false);
        var material = new AdjustmentRequest(fixture.productId(), fixture.warehouseId(), BigDecimal.ONE,
                AdjustmentDirection.IN, "Count reconciliation");

        WarehouseFixture.login(primary, "WAREHOUSE");
        UUID self = adjustmentReviews.request(material);
        assertThrows(ConflictException.class, () -> adjustmentReviews.approve(self));

        WarehouseFixture.login(requester, "WAREHOUSE");
        UUID request = adjustmentReviews.request(material);
        var pending = adjustmentReviews.pending().stream().filter(row -> row.id().equals(request)).findFirst().orElseThrow();
        assertFalse(pending.canApprove());
        assertThrows(NotFoundException.class, () -> adjustmentReviews.approve(request));

        WarehouseFixture.login(primary, "WAREHOUSE");
        assertTrue(adjustmentReviews.pending().stream().anyMatch(row -> row.id().equals(request) && row.canApprove()));
        var start = new java.util.concurrent.CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Boolean> approve = () -> {
                WarehouseFixture.login(primary, "WAREHOUSE");
                try {
                    start.await(5, TimeUnit.SECONDS);
                    adjustmentReviews.approve(request);
                    return true;
                } catch (ConflictException conflict) {
                    return false;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            };
            var first = pool.submit(approve);
            var second = pool.submit(approve);
            assertNotEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
        assertBalance(fixture, "6.000", "0.000", "6.000");
        assertThrows(ConflictException.class, () -> adjustmentReviews.approve(request));

        WarehouseFixture.login(requester, "WAREHOUSE");
        UUID stale = adjustmentReviews.request(material);
        jdbc.update("UPDATE stock_balances SET quantity=quantity+1 WHERE product_id=? AND warehouse_id=?",
                fixture.productId(), fixture.warehouseId());
        WarehouseFixture.login(primary, "WAREHOUSE");
        assertThrows(ConflictException.class, () -> adjustmentReviews.approve(stale));
        assertBalance(fixture, "7.000", "0.000", "7.000");
    }

    @Test
    void reservationSettingDefaultsToEnabledAndInvalidCreatorIdsAreRejected() {
        assertEquals("true", jdbc.queryForObject(
                "SELECT value FROM system_settings WHERE key = 'reservation_enabled'",
                String.class
        ));
        Fixture fixture = fixture(BigDecimal.ONE, BigDecimal.ZERO, false);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                jdbc.update("""
                        UPDATE stock_balances
                        SET reserved_qty = quantity + 1
                        WHERE product_id = ? AND warehouse_id = ?
                        """, fixture.productId(), fixture.warehouseId()));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                jdbc.update("""
                        INSERT INTO stock_movements(
                            id, product_id, warehouse_id, movement_type,
                            quantity_delta, reference_type, created_by
                        )
                        VALUES (?, ?, ?, 'ADJUSTMENT_IN', 1, 'TEST', ?)
                        """, UUID.randomUUID(), fixture.productId(), fixture.warehouseId(),
                        UUID.randomUUID()));
    }

    private boolean tryReserve(
            Fixture fixture,
            CountDownLatch ready,
            CountDownLatch start
    ) throws InterruptedException {
        ready.countDown();
        start.await();
        try {
            return inventory.reserveStock(
                    fixture.productId(), fixture.warehouseId(), new BigDecimal("7.000")
            );
        } catch (ConflictException expected) {
            return false;
        }
    }

    private void assertBalance(Fixture fixture, String quantity, String reserved, String available) {
        var row = balances.findBalances(fixture.warehouseId(), fixture.productId(), null, true).get(0);
        assertEquals(new BigDecimal(quantity), row.getQuantity());
        assertEquals(new BigDecimal(reserved), row.getReservedQuantity());
        assertEquals(new BigDecimal(available), row.getAvailableQuantity());
    }

    private Fixture fixture(BigDecimal quantity, BigDecimal averageCost, boolean costKnown) {
        UUID unitId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID warehouseId = createWarehouse();
        UUID customerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID orderItemId = UUID.randomUUID();

        jdbc.update("INSERT INTO units(id, code, name, allows_decimal) VALUES (?, ?, 'Each', true)",
                unitId, "U-" + unitId.toString().substring(0, 8));
        jdbc.update("INSERT INTO categories(id, name) VALUES (?, ?)",
                categoryId, "C-" + categoryId.toString().substring(0, 8));
        jdbc.update("""
                INSERT INTO products(id, name, sku, category_id, unit_id)
                VALUES (?, 'Test Product', ?, ?, ?)
                """, productId, "S-" + productId.toString().substring(0, 8), categoryId, unitId);
        jdbc.update("INSERT INTO customers(id, code, name) VALUES (?, ?, 'Test Customer')",
                customerId, "C-" + customerId.toString().substring(0, 8));
        jdbc.update("""
                INSERT INTO sales_orders(id, order_number, customer_id, warehouse_id, order_date)
                VALUES (?, ?, ?, ?, ?)
                """, orderId, "SO-" + orderId.toString().substring(0, 8), customerId,
                warehouseId, LocalDate.now());
        jdbc.update("""
                INSERT INTO sales_order_items(
                    id, sales_order_id, product_id, quantity, unit_price, line_total
                )
                VALUES (?, ?, ?, 20.000, 1.00, 20.00)
                """, orderItemId, orderId, productId);
        jdbc.update("""
                INSERT INTO stock_balances(
                    id, product_id, warehouse_id, quantity, updated_at,
                    avg_cost, avg_cost_known, reserved_qty
                )
                VALUES (?, ?, ?, ?, now(), ?, ?, 0)
                """, UUID.randomUUID(), productId, warehouseId, quantity, averageCost, costKnown);
        return new Fixture(productId, warehouseId, orderItemId);
    }

    private UUID createWarehouse() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO warehouses(id, code, name, address, active, created_at, updated_at)
                VALUES (?, ?, 'Test Warehouse', 'Test address', true, now(), now())
                """, id, "W-" + id.toString().substring(0, 8));
        return id;
    }

    private record Fixture(UUID productId, UUID warehouseId, UUID orderItemId) {
    }
}
