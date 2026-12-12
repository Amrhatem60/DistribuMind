package com.distribumind.modules.inventory;

import org.junit.jupiter.api.extension.RegisterExtension;
import com.distribumind.shared.integration.DisposablePostgres;

import com.distribumind.shared.integration.WarehouseFixture;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.application.service.CurrentUserService;
import com.distribumind.modules.inventory.application.service.AdjustmentReviewService;
import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.AdjustmentDirection;
import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.AdjustmentRequest;
import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.modules.inventory.application.service.InventoryService;
import com.distribumind.modules.inventory.application.service.InventoryOpeningService;
import com.distribumind.modules.inventory.api.RetryInventoryTransaction;
import com.distribumind.modules.inventory.infrastructure.InventoryTransactionRetry;
import com.distribumind.modules.inventory.application.service.transfer.StockTransferService;
import com.distribumind.modules.inventory.presentation.dto.transfer.StockTransferDtos.*;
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
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "inventory.opening.enabled=true"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({com.distribumind.modules.warehouses.application.service.WarehouseAccess.class,
        com.distribumind.shared.approval.IndependentApproval.class,
        InventoryPostgresIntegrationTest.FixtureConfiguration.class,
        InventoryOpeningService.class,
        InventoryTransactionRetry.class,

        InventoryService.class, com.distribumind.modules.inventory.application.service.InventoryPosting.class,
        AdjustmentReviewService.class,
        AuditService.class,
        StockTransferService.class,
        com.distribumind.modules.inventory.infrastructure.persistence.repository.transfer.TransferCustodyRepository.class,
        SalesOrderReservationService.class,
        WarehouseService.class,
        CurrentUserService.class,
        SystemSettingsService.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class InventoryPostgresIntegrationTest {
    @RegisterExtension
    static final DisposablePostgres postgres =
            new DisposablePostgres("postgres:16-alpine");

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

    @Autowired
    private RetryFixture retryFixture;

    @Autowired
    private InventoryOpeningService openings;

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
    void transferCarriesExactValueAndReaveragesExistingDestination() {
        Fixture fixture = fixture(new BigDecimal("100.000"), new BigDecimal("10.0000"), true);
        UUID destination = createWarehouse();
        inventory.recordGoodsReceipt(UUID.randomUUID(), destination, List.of(
                new InventoryService.ReceiptStockLine(fixture.productId(), new BigDecimal("100"), new BigDecimal("20"))));
        UUID id = UUID.randomUUID();
        inventory.dispatchTransfer(id, fixture.warehouseId(), destination, List.of(
                new InventoryService.TransferStockLine(fixture.productId(), new BigDecimal("10"))));
        inventory.receiveTransfer(id, destination, 1);

        assertEquals(new BigDecimal("900.000000"), value(fixture.warehouseId(), fixture.productId()));
        assertEquals(new BigDecimal("2100.000000"), value(destination, fixture.productId()));
        assertEquals(new BigDecimal("19.090909"), balances.findBalances(destination, fixture.productId(), null, true)
                .get(0).getAverageCost());
        assertEquals(2, jdbc.queryForObject("""
                SELECT count(*) FROM inventory_operations WHERE source_id=? AND abs(carrying_value_delta)=100
                """, Integer.class, id));
    }

    private BigDecimal value(UUID warehouse, UUID product) {
        return balances.findBalances(warehouse, product, null, true).get(0).getCarryingValue();
    }

    @Test
    void weightedAverageAndFractionalDepletionConserveCapturedValue() {
        Fixture stock = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        receive(stock, UUID.randomUUID(), "100", "10");
        receive(stock, UUID.randomUUID(), "100", "14");
        assertBalance(stock, "200.000", "0.000", "200.000");
        assertEquals(new BigDecimal("2400.000000"), value(stock.warehouseId(), stock.productId()));
        assertEquals(new BigDecimal("12.000000"), balances.findBalances(stock.warehouseId(),
                stock.productId(), null, true).get(0).getAverageCost());

        Fixture fraction = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        receive(fraction, UUID.randomUUID(), "1", "1");
        receive(fraction, UUID.randomUUID(), "2", "0");
        var first = issue(fraction, "1");
        var second = issue(fraction, "1");
        var last = issue(fraction, "1");
        assertEquals(new BigDecimal("-0.333333"), movementValue(first));
        assertEquals(new BigDecimal("-0.333334"), movementValue(second));
        assertEquals(new BigDecimal("-0.333333"), movementValue(last));
        assertEquals(new BigDecimal("0.000000"), value(fraction.warehouseId(), fraction.productId()));
        assertNull(balances.findBalances(fraction.warehouseId(), fraction.productId(), null, true).get(0).getAverageCost());
    }

    @Test
    void receiptCompensationUsesCumulativeOriginalValueAndClearsTheLastResidual() {
        Fixture f=fixture(BigDecimal.ZERO,BigDecimal.ZERO,false);
        UUID receipt=UUID.randomUUID(), line=UUID.randomUUID();
        var original=new BigDecimal("0.003");
        inventory.recordGoodsReceipt(receipt,f.warehouseId(),List.of(new InventoryService.ReceiptStockLine(
                line,f.productId(),original,new BigDecimal("333.3333"))));
        UUID requester=WarehouseFixture.account(jdbc,UUID.randomUUID()+"@test","WAREHOUSE");
        UUID reviewer=WarehouseFixture.account(jdbc,UUID.randomUUID()+"@test","FINANCE");
        for (String expected : List.of("-0.333333","-0.333334","-0.333333")) {
            var result=compensate(f,receipt,line,original,new BigDecimal("0.001"),requester,reviewer);
            assertNull(result.holdReason());
            assertEquals(new BigDecimal(expected),movementValue(result.operation()));
        }
        assertBalance(f,"0.000","0.000","0.000");
        assertEquals(new BigDecimal("0.000000"),value(f.warehouseId(),f.productId()));
        assertEquals(3,jdbc.queryForObject("""
                SELECT count(*) FROM inventory_operations c JOIN inventory_operations o ON o.id=c.compensates_id
                WHERE o.source_id=? AND o.carrying_value_delta=1.000000
                """,Integer.class,receipt));
    }

    @Test
    void receiptCompensationCannotBypassInventoryDependenciesOrRaceStockWriters() throws Exception {
        UUID requester=WarehouseFixture.account(jdbc,UUID.randomUUID()+"@test","WAREHOUSE");
        UUID reviewer=WarehouseFixture.account(jdbc,UUID.randomUUID()+"@test","FINANCE");
        for (String dependency:List.of("RESERVATION","ISSUE","TRANSFER","RETURN")) {
            Fixture f=fixture(BigDecimal.ZERO,BigDecimal.ZERO,false);
            UUID receipt=UUID.randomUUID(), line=UUID.randomUUID();
            inventory.recordGoodsReceipt(receipt,f.warehouseId(),List.of(new InventoryService.ReceiptStockLine(
                    line,f.productId(),BigDecimal.TEN,BigDecimal.TEN)));
            switch(dependency) {
                case "RESERVATION" -> assertTrue(inventory.reserveStock(f.productId(),f.warehouseId(),BigDecimal.ONE));
                case "ISSUE" -> issue(f,"1");
                case "TRANSFER" -> inventory.shipReservedTransfer(UUID.randomUUID(),f.warehouseId(),
                        new InventoryService.TransferStockLine(UUID.randomUUID(),f.productId(),BigDecimal.ONE));
                case "RETURN" -> inventory.restockReturn(UUID.randomUUID(),UUID.randomUUID(),f.productId(),
                        f.warehouseId(),BigDecimal.ONE,BigDecimal.TEN);
                default -> throw new AssertionError(dependency);
            }
            BigDecimal before=value(f.warehouseId(),f.productId());
            assertEquals("DEPENDENT_OR_RESERVED_INVENTORY",compensate(f,receipt,line,BigDecimal.TEN,BigDecimal.ONE,
                    requester,reviewer).holdReason(),dependency);
            assertEquals(before,value(f.warehouseId(),f.productId()));
        }
        for (String contender : List.of("RESERVATION","ISSUE","TRANSFER")) {
            Fixture f=fixture(BigDecimal.ZERO,BigDecimal.ZERO,false);
            UUID receipt=UUID.randomUUID(), line=UUID.randomUUID();
            inventory.recordGoodsReceipt(receipt,f.warehouseId(),List.of(new InventoryService.ReceiptStockLine(
                    line,f.productId(),BigDecimal.TEN,BigDecimal.TEN)));
            var outcomes=race(() -> {
                var result=compensate(f,receipt,line,BigDecimal.TEN,BigDecimal.TEN,requester,reviewer);
                if (result.holdReason()!=null) throw new ConflictException(result.holdReason());
            },() -> {
                switch (contender) {
                    case "RESERVATION" -> assertTrue(inventory.reserveStock(f.productId(),f.warehouseId(),BigDecimal.TEN));
                    case "ISSUE" -> issue(f,"10");
                    case "TRANSFER" -> inventory.shipReservedTransfer(UUID.randomUUID(),f.warehouseId(),
                            new InventoryService.TransferStockLine(UUID.randomUUID(),f.productId(),BigDecimal.TEN));
                    default -> throw new AssertionError(contender);
                }
            });
            assertNotEquals(outcomes.get(0),outcomes.get(1),contender);
            if (!outcomes.get(0) && contender.equals("RESERVATION")) {
                assertBalance(f,"10.000","10.000","0.000");
            } else {
                assertBalance(f,"0.000","0.000","0.000");
                assertEquals(new BigDecimal("0.000000"),value(f.warehouseId(),f.productId()));
            }
        }
    }

    private com.distribumind.modules.inventory.application.service.InventoryPosting.CompensationResult compensate(Fixture f,UUID receipt,UUID line,BigDecimal accepted,
                                                            BigDecimal quantity,UUID requester,UUID reviewer) {
        java.time.Instant now=java.time.Instant.now();
        return inventory.compensateGoodsReceipt(receipt,line,UUID.randomUUID(),f.warehouseId(),f.productId(),accepted,
                quantity,"Independently verified isolated correction",requester,reviewer,now.minusSeconds(60),now.plusSeconds(60));
    }

    @Test
    void concurrentFirstPoolCreationAndReplaysHaveOnlyOneEffectPerSource() throws Exception {
        Fixture stock = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        UUID newWarehouse = createWarehouse();
        Fixture target = new Fixture(stock.productId(), newWarehouse, stock.orderItemId());
        UUID receipt = UUID.randomUUID();
        var executor = Executors.newFixedThreadPool(3);
        var ready = new CountDownLatch(3);
        var start = new CountDownLatch(1);
        try {
            List<java.util.concurrent.Future<?>> jobs = new java.util.ArrayList<>();
            for (UUID id : List.of(receipt, receipt, UUID.randomUUID())) {
                jobs.add(executor.submit(() -> {
                    ready.countDown();
                    assertTrue(start.await(5, TimeUnit.SECONDS));
                    receive(target, id, "10", "2");
                    return null;
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (var job : jobs) job.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
        assertBalance(target, "20.000", "0.000", "20.000");
        assertEquals(new BigDecimal("40.000000"), value(newWarehouse, stock.productId()));
        assertEquals(2, journalCount(target));
        assertThrows(ConflictException.class, () -> receive(target, receipt, "10", "3"));
        assertEquals(2, journalCount(target));
    }

    @Test
    void unknownReturnKeepsKnownSubtotalAndBlocksIssue() {
        Fixture empty = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        inventory.restockReturn(UUID.randomUUID(), UUID.randomUUID(), empty.productId(), empty.warehouseId(),
                BigDecimal.ONE, new BigDecimal("4.250000"));
        assertEquals(new BigDecimal("4.250000"), value(empty.warehouseId(), empty.productId()));
        Fixture unknown = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        inventory.restockReturn(UUID.randomUUID(), UUID.randomUUID(), unknown.productId(), unknown.warehouseId(),
                BigDecimal.ONE, null);
        assertNull(value(unknown.warehouseId(), unknown.productId()));
        Fixture stock = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        receive(stock, UUID.randomUUID(), "2", "0");
        assertEquals(new BigDecimal("0.000000"), value(stock.warehouseId(), stock.productId()));
        inventory.restockReturn(UUID.randomUUID(), UUID.randomUUID(), stock.productId(), stock.warehouseId(),
                BigDecimal.ONE, new BigDecimal("4.000000"));
        assertEquals(new BigDecimal("4.000000"), value(stock.warehouseId(), stock.productId()));
        inventory.restockReturn(UUID.randomUUID(), UUID.randomUUID(), stock.productId(), stock.warehouseId(),
                BigDecimal.ONE, null);
        var balance = balances.findBalances(stock.warehouseId(), stock.productId(), null, true).get(0);
        assertEquals("INCOMPLETE", balance.getValuationState());
        assertEquals(new BigDecimal("4.000000"), balance.getKnownValueSubtotal());
        assertNull(balance.getCarryingValue());
        assertThrows(ConflictException.class, () -> issue(stock, "1"));
        receive(stock, UUID.randomUUID(), "1", "9");
        balance = balances.findBalances(stock.warehouseId(), stock.productId(), null, true).get(0);
        assertEquals("INCOMPLETE", balance.getValuationState());
        assertEquals(new BigDecimal("13.000000"), balance.getKnownValueSubtotal());
    }

    @Test
    void invalidSecondLineRollsBackFirstEffectAndJournal() {
        Fixture stock = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        assertThrows(ConflictException.class, () -> inventory.recordGoodsReceipt(UUID.randomUUID(), stock.warehouseId(),
                List.of(new InventoryService.ReceiptStockLine(UUID.randomUUID(), stock.productId(), BigDecimal.ONE, BigDecimal.ONE),
                        new InventoryService.ReceiptStockLine(UUID.randomUUID(), stock.productId(), new BigDecimal("0.0001"), BigDecimal.ONE))));
        assertEquals(0, journalCount(stock));
        assertBalance(stock, "0.000", "0.000", "0.000");
    }

    @Test
    void quantityAndCostWidthsRejectOverflowWithoutWrappingOrRoundingQuantity() {
        Fixture stock = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        receive(stock, UUID.randomUUID(), "9999999999999.999", "999999999999.9999");
        assertEquals(new BigDecimal("9999999999999998000000000.000000"),
                value(stock.warehouseId(), stock.productId()).setScale(6));
        assertThrows(ConflictException.class, () -> receive(stock, UUID.randomUUID(), "0.001", "1"));
        assertThrows(ConflictException.class, () -> receive(stock, UUID.randomUUID(), "1", "1000000000000"));
        assertBalance(stock, "9999999999999.999", "0.000", "9999999999999.999");
        assertEquals(1, journalCount(stock));
    }

    @Test
    void opposingProductOrderPostsAndSourceUniquenessAreEnforcedByPostgres() throws Exception {
        Fixture first = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        Fixture second = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        var left = new InventoryService.ReceiptStockLine(first.productId(), BigDecimal.ONE, BigDecimal.TEN);
        var right = new InventoryService.ReceiptStockLine(second.productId(), BigDecimal.ONE, BigDecimal.TEN);
        UUID receipt = UUID.randomUUID();
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> inventory.recordGoodsReceipt(receipt, first.warehouseId(), List.of(left, right)));
            var b = pool.submit(() -> inventory.recordGoodsReceipt(UUID.randomUUID(), first.warehouseId(), List.of(right, left)));
            a.get(10, TimeUnit.SECONDS);
            b.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertEquals(new BigDecimal("20.000000"), value(first.warehouseId(), first.productId()));
        assertEquals(new BigDecimal("20.000000"), value(first.warehouseId(), second.productId()));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO inventory_operations(id,source_type,source_id,source_line_id,event,product_id,warehouse_id,
                    quantity_delta,reservation_delta,cost_provenance,valuation_state,payload_hash)
                SELECT gen_random_uuid(),source_type,source_id,source_line_id,event,product_id,warehouse_id,
                    quantity_delta,reservation_delta,cost_provenance,valuation_state,payload_hash
                FROM inventory_operations WHERE source_id=? AND product_id=?
                """, receipt, first.productId()));
        assertThrows(org.springframework.dao.DataAccessException.class, () -> jdbc.update("""
                UPDATE inventory_operations SET reason='attempted rewrite' WHERE source_id=?
                """, receipt));
        assertThrows(org.springframework.dao.DataAccessException.class, () -> jdbc.update("""
                DELETE FROM stock_movements WHERE reference_id=?
                """, receipt));
        assertEquals(2, journalCount(first));
    }

    @Test
    void retryStartsIndependentTransactionsAndCommitsOnlyOnce() {
        Fixture stock = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        String[] transactions = new String[3];
        retryFixture.post(stock, UUID.randomUUID(), transactions);
        assertNotEquals(transactions[0], transactions[1]);
        assertNotEquals(transactions[1], transactions[2]);
        assertEquals(1, journalCount(stock));
        assertEquals(new BigDecimal("10.000000"), value(stock.warehouseId(), stock.productId()));
    }

    @Test
    void syntheticIndependentOpeningPreservesQuantityAndPriorCostEvidence() {
        Fixture stock = fixture(new BigDecimal("5"), new BigDecimal("12.3456"), true);
        jdbc.update("""
                UPDATE stock_balances SET valuation_state='PENDING_OPENING',known_value=NULL
                WHERE warehouse_id=? AND product_id=?
                """, stock.warehouseId(), stock.productId());
        assertNull(value(stock.warehouseId(), stock.productId()));
        assertThrows(ConflictException.class, () -> issue(stock, "1"));
        UUID warehouse = WarehouseFixture.account(jdbc, "b1-opening-site@example.test", "WAREHOUSE", "FINANCE");
        WarehouseFixture.term(jdbc, stock.warehouseId(), warehouse, true);
        UUID finance = WarehouseFixture.account(jdbc, "b1-opening-finance@example.test", "FINANCE");
        WarehouseFixture.login("b1-opening-site@example.test", "WAREHOUSE", "FINANCE");
        UUID request = openings.request(new InventoryOpeningService.Evidence(stock.productId(), stock.warehouseId(),
                new BigDecimal("5.000"), new BigDecimal("0.000"), new BigDecimal("61.728000"), Instant.now().minusSeconds(30),
                "ISOLATED FIXTURE ONLY - opening reconciliation", "ISOLATED FIXTURE ONLY - approved cutoff"));
        assertThrows(ConflictException.class, () -> openings.approve(request));
        WarehouseFixture.login("b1-opening-finance@example.test", "FINANCE");
        openings.approve(request);
        assertEquals(new BigDecimal("61.728000"), value(stock.warehouseId(), stock.productId()));
        assertBalance(stock, "5.000", "0.000", "5.000");
        assertEquals(finance, jdbc.queryForObject("SELECT reviewer_id FROM inventory_operations WHERE source_id=?",
                UUID.class, request));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM stock_movements WHERE warehouse_id=? AND product_id=?",
                Integer.class, stock.warehouseId(), stock.productId()));
    }

    @TestConfiguration
    static class FixtureConfiguration {
        @Bean
        com.fasterxml.jackson.databind.ObjectMapper objectMapper() {
            return new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
        }

        @Bean
        RetryFixture retryFixture(JdbcTemplate jdbc, InventoryService inventory) {
            return new RetryFixture(jdbc, inventory);
        }
    }

    static class RetryFixture {
        private final JdbcTemplate jdbc;
        private final InventoryService inventory;

        RetryFixture(JdbcTemplate jdbc, InventoryService inventory) {
            this.jdbc = jdbc;
            this.inventory = inventory;
        }

        @RetryInventoryTransaction
        @Transactional
        public void post(Fixture fixture, UUID document, String[] transactions) {
            int attempt = (int) java.util.Arrays.stream(transactions).filter(java.util.Objects::nonNull).count();
            transactions[attempt] = jdbc.queryForObject("SELECT pg_current_xact_id()::text", String.class);
            inventory.recordGoodsReceipt(document, fixture.warehouseId(), List.of(new InventoryService.ReceiptStockLine(
                    fixture.productId(), BigDecimal.ONE, BigDecimal.TEN)));
            if (attempt < 2) {
                jdbc.execute("DO $$ BEGIN RAISE EXCEPTION 'retry fixture' USING ERRCODE='40001'; END $$");
            }
        }
    }

    private void receive(Fixture stock, UUID document, String quantity, String price) {
        inventory.recordGoodsReceipt(document, stock.warehouseId(), List.of(new InventoryService.ReceiptStockLine(
                stock.productId(), new BigDecimal(quantity), new BigDecimal(price))));
    }

    private UUID issue(Fixture stock, String quantity) {
        return inventory.issueForFulfilment(UUID.randomUUID(), stock.orderItemId(), stock.productId(),
                stock.warehouseId(), new BigDecimal(quantity));
    }

    private BigDecimal movementValue(UUID operation) {
        return jdbc.queryForObject("SELECT carrying_value_delta FROM inventory_operations WHERE id=?", BigDecimal.class, operation);
    }

    private Integer journalCount(Fixture stock) {
        return jdbc.queryForObject("SELECT count(*) FROM inventory_operations WHERE warehouse_id=? AND product_id=?",
                Integer.class, stock.warehouseId(), stock.productId());
    }

    @Test
    void stagedTransferReservesFortyAndKeepsPartialCustodyUntilClosure() {
        var f = transferFixture("100", "10", "40");
        login(f.requester());
        assertEquals("RESERVED", command(f, Action.RESERVE, evidence()).status());
        assertBalance(f.stock(), "100.000", "40.000", "60.000");
        assertEquals(new BigDecimal("1000.000000"), value(f.stock().warehouseId(), f.stock().productId()));
        assertThrows(NotFoundException.class, () -> command(f, Action.RELEASE, evidence()));
        assertThrows(ConflictException.class, () -> transfers.post(f.transfer().id()));
        var peer = "peer-" + UUID.randomUUID() + "@test";
        WarehouseFixture.account(jdbc, peer, "WAREHOUSE", "FINANCE");
        WarehouseFixture.login(peer, "WAREHOUSE", "FINANCE");
        assertThrows(NotFoundException.class, () -> transfers.get(f.transfer().id()));
        login(f.sourcePrimary());
        assertEquals("RELEASED", command(f, Action.RELEASE, evidence()).status());
        login(f.requester());
        Command dispatch = evidence();
        var sent = command(f, Action.DISPATCH, dispatch);
        assertEquals("IN_TRANSIT", sent.status());
        assertEquals("IN_TRANSIT", command(f, Action.DISPATCH, dispatch).status());
        assertThrows(ConflictException.class, () -> command(f, Action.DISPATCH, evidence()));
        assertBalance(f.stock(), "60.000", "0.000", "60.000");
        assertEquals(new BigDecimal("600.000000"), value(f.stock().warehouseId(), f.stock().productId()));
        assertEquals(new BigDecimal("400.000000"), sent.custody().get(0).remainingValue());
        assertThrows(NotFoundException.class, () -> command(f, Action.RECEIVE, quantities(f, "38")));
        login(f.destinationPrimary());
        var partial = command(f, Action.RECEIVE, quantities(f, "38"));
        assertEquals("IN_TRANSIT", partial.status());
        assertEquals(new BigDecimal("2.000"), partial.custody().get(0).remainingQuantity());
        assertEquals(new BigDecimal("20.000000"), partial.custody().get(0).remainingValue());
        assertEquals(new BigDecimal("380.000000"), value(f.destination(), f.stock().productId()));
        assertThrows(ConflictException.class, () -> command(f, Action.RECEIVE, quantities(f, "3")));
        login(f.sourcePrimary());
        assertThrows(ConflictException.class, () -> command(f, Action.CLOSE, evidence()));
        assertThrows(ConflictException.class, () -> command(f, Action.CANCEL, evidence()));
        login(f.destinationPrimary());
        assertEquals("RECEIVED", command(f, Action.RECEIVE, quantities(f, "2")).status());
        login(f.sourcePrimary());
        assertEquals("CLOSED", command(f, Action.CLOSE, evidence()).status());
        assertEquals(new BigDecimal("400.000000"), value(f.destination(), f.stock().productId()));
        assertEquals(1, auditCount(f, "DISPATCH"));
        assertEquals(2, auditCount(f, "RECEIVE"));
        assertEquals(1, auditCount(f, "CLOSE"));
    }

    @Test
    void transferCustodyConservesDifferentAveragesAndFinalRoundingResidual() {
        var f = transferFixture("100", "10", "10");
        receive(new Fixture(f.stock().productId(), f.destination(), f.stock().orderItemId()), UUID.randomUUID(), "100", "20");
        dispatch(f);
        assertEquals(new BigDecimal("900.000000"), value(f.stock().warehouseId(), f.stock().productId()));
        assertEquals(new BigDecimal("100.000000"), transfers.get(f.transfer().id()).custody().get(0).remainingValue());
        login(f.destinationPrimary());
        command(f, Action.RECEIVE, quantities(f, "10"));
        assertEquals(new BigDecimal("2100.000000"), value(f.destination(), f.stock().productId()));
        assertEquals(new BigDecimal("19.090909"), balances.findBalances(f.destination(), f.stock().productId(), null, true)
                .get(0).getAverageCost());
        var residual = transferFixture("0", "0", "3");
        receive(residual.stock(), UUID.randomUUID(), "1", "1");
        receive(residual.stock(), UUID.randomUUID(), "2", "0");
        dispatch(residual);
        login(residual.destinationPrimary());
        for (String expected : List.of("0.333333", "0.333334", "0.333333")) {
            Command receipt = quantities(residual, "1");
            var result = command(residual, Action.RECEIVE, receipt);
            var event = result.history().stream().filter(e -> e.id().equals(receipt.commandId())).findFirst().orElseThrow();
            assertEquals(new BigDecimal(expected), event.lines().get(0).value());
        }
        assertEquals(new BigDecimal("1.000000"), value(residual.destination(), residual.stock().productId()));
        assertEquals(new BigDecimal("0.000000"), transfers.get(residual.transfer().id()).custody().get(0).remainingValue());
    }

    @Test
    void shortCustodyCanBeReceivedReturnedOrWrittenOffOnlyAfterIndependentReview() {
        for (Disposition disposition : Disposition.values()) {
            var f = transferFixture("100", "10", "40");
            dispatch(f);
            login(f.destinationPrimary());
            command(f, Action.RECEIVE, quantities(f, "38"));
            login(f.requester());
            Command held = new Command(UUID.randomUUID(), 1, "Verified shortage", null, "Last verified at source handover",
                    null, DiscrepancyKind.SHORT, null, null, quantities(f, "2").lines());
            var opened = command(f, Action.INVESTIGATE, held).discrepancies().get(0);
            login(f.destinationPrimary());
            assertThrows(ConflictException.class, () -> command(f, Action.RECEIVE, quantities(f, "2")));
            String finance = "finance-" + UUID.randomUUID() + "@test";
            UUID financeId = WarehouseFixture.account(jdbc, finance, "FINANCE");
            login(f.requester());
            command(f, Action.PROPOSE, resolution(opened.id(), disposition, disposition == Disposition.LOSS ? financeId : null));
            assertThrows(NotFoundException.class, () -> command(f, Action.CONFIRM_SOURCE, resolution(opened.id(), null, null)));
            login(f.sourcePrimary());
            command(f, Action.CONFIRM_SOURCE, resolution(opened.id(), null, null));
            login(f.destinationPrimary());
            command(f, Action.CONFIRM_DESTINATION, resolution(opened.id(), null, null));
            if (disposition == Disposition.LOSS) {
                login(f.sourcePrimary());
                assertThrows(ConflictException.class, () -> command(f, Action.RESOLVE, resolution(opened.id(), null, null)));
                WarehouseFixture.login(finance, "FINANCE");
                command(f, Action.APPROVE_LOSS, resolution(opened.id(), null, null));
                assertThrows(NotFoundException.class, () -> command(f, Action.RESOLVE, resolution(opened.id(), null, null)));
            }
            login(disposition == Disposition.RECEIVE ? f.destinationPrimary() : f.sourcePrimary());
            Command execute = resolution(opened.id(), null, null);
            assertEquals("RECEIVED", command(f, Action.RESOLVE, execute).status());
            assertEquals("RECEIVED", command(f, Action.RESOLVE, execute).status());
            assertThrows(ConflictException.class, () -> command(f, Action.RESOLVE, resolution(opened.id(), null, null)));
            assertEquals(new BigDecimal(disposition == Disposition.LOSS ? "980.000000" : "1000.000000"),
                    value(f.destination(), f.stock().productId()).add(value(f.stock().warehouseId(), f.stock().productId())));
            login(f.sourcePrimary());
            assertEquals("CLOSED", command(f, Action.CLOSE, evidence()).status());
            assertEquals(1, auditCount(f, "RESOLVE"));
        }
    }

    @Test
    void materialRevisionReleasesOldReservationAndInvalidatesRelease() {
        var f = transferFixture("10", "3", "7");
        login(f.requester());
        command(f, Action.RESERVE, evidence());
        login(f.sourcePrimary());
        command(f, Action.RELEASE, evidence());
        login(f.requester());
        var revision = command(f, Action.REVISE, quantities(f, "6"));
        assertEquals(2, revision.revision());
        assertBalance(f.stock(), "10.000", "0.000", "10.000");
        assertThrows(ConflictException.class, () -> command(f, Action.DISPATCH, evidence()));
        Command next = new Command(UUID.randomUUID(), 2, "Test review", null, null, null, null, null, null, null);
        command(f, Action.RESERVE, next);
        login(f.sourcePrimary());
        assertEquals("CANCELLED", command(f, Action.CANCEL, new Command(UUID.randomUUID(), 2, "Test cancel", null,
                null, null, null, null, null, null)).status());
        assertBalance(f.stock(), "10.000", "0.000", "10.000");
    }

    @Test
    void pendingIncompleteAndLegacyCustodyRemainHeld() {
        var f = transferFixture("10", "3", "7");
        for (String state : List.of("PENDING_OPENING", "INCOMPLETE")) {
            jdbc.update("""
                    UPDATE stock_balances SET valuation_state=?,known_value=?
                    WHERE product_id=? AND warehouse_id=?
                    """, state, state.equals("INCOMPLETE") ? BigDecimal.ZERO : null, f.stock().productId(), f.stock().warehouseId());
            login(f.requester());
            assertThrows(ConflictException.class, () -> command(f, Action.RESERVE, evidence()));
            assertEquals("DRAFT", transfers.get(f.transfer().id()).status());
            assertNull(value(f.stock().warehouseId(), f.stock().productId()));
        }
        UUID legacy = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO stock_transfers(id,source_warehouse_id,destination_warehouse_id,status,dispatched_at)
                VALUES (?,?,?,'IN_TRANSIT',now())
                """, legacy, f.stock().warehouseId(), f.destination());
        login(f.destinationPrimary());
        assertNotNull(transfers.get(legacy).hold());
        assertEquals("LEGACY_DISPATCH_EVIDENCE_INCOMPLETE", transfers.get(legacy).legacyClassification());
        assertThrows(ConflictException.class, () -> transfers.command(legacy, Action.RECEIVE, quantities(f, "1")));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM transfer_events WHERE transfer_id=?", Integer.class, legacy));
    }

    @Test
    void revokingTheReleaseReviewerHoldsDispatchDespiteAnEligibleSourceOperator() {
        var f = transferFixture("10", "3", "7");
        login(f.requester());
        command(f, Action.RESERVE, evidence());
        login(f.sourcePrimary());
        command(f, Action.RELEASE, evidence());
        UUID replacement = WarehouseFixture.account(jdbc, "replacement-" + UUID.randomUUID() + "@test", "WAREHOUSE");
        jdbc.update("UPDATE warehouses SET operational_active=false WHERE id=?", f.stock().warehouseId());
        jdbc.update("""
                UPDATE warehouse_assignments SET ends_at=clock_timestamp(),ended_by=user_id,end_reason='Fixture replacement'
                WHERE warehouse_id=? AND kind='PRIMARY_MANAGER' AND ends_at IS NULL
                """, f.stock().warehouseId());
        WarehouseFixture.term(jdbc, f.stock().warehouseId(), replacement, true);
        login(f.requester());
        assertNotNull(transfers.get(f.transfer().id()).hold());
        assertThrows(ConflictException.class, () -> command(f, Action.DISPATCH, evidence()));
        assertEquals(0, auditCount(f, "DISPATCH"));
        assertBalance(f.stock(), "10.000", "7.000", "3.000");
    }

    @Test
    void rejectedReceiptPlacesUnsellableQuantityAndValueUnderEvidenceHold() {
        var f = transferFixture("10", "3", "10");
        dispatch(f);
        login(f.destinationPrimary());
        var receipt = new Command(UUID.randomUUID(), 1, "Eight sound, two damaged", null, "Receiving quarantine",
                null, DiscrepancyKind.DAMAGED, null, null,
                List.of(new QuantityLine(f.transfer().items().get(0).id(), new BigDecimal("8"), new BigDecimal("2"))));
        var posted = command(f, Action.RECEIVE, receipt);
        assertEquals("IN_TRANSIT", posted.status());
        assertEquals(new BigDecimal("24.000000"), value(f.destination(), f.stock().productId()));
        assertEquals(new BigDecimal("6.000000"), posted.custody().get(0).remainingValue());
        assertEquals(new BigDecimal("2.000"), posted.discrepancies().get(0).quantity());
        assertEquals("Receiving quarantine", posted.discrepancies().get(0).location());
        assertThrows(ConflictException.class, () -> command(f, Action.RECEIVE, quantities(f, "2")));
    }

    @Test
    void transferReservationCompetesWithSalesAndDispatchSerializesWithCancel() throws Exception {
        var f = transferFixture("10", "3", "7");
        var first = race(() -> {
            login(f.requester());
            command(f, Action.RESERVE, evidence());
        }, () -> assertTrue(inventory.reserveStock(f.stock().productId(), f.stock().warehouseId(), new BigDecimal("7"))));
        assertNotEquals(first.get(0), first.get(1));
        assertBalance(f.stock(), "10.000", "7.000", "3.000");
        var g = transferFixture("10", "3", "7");
        login(g.requester());
        command(g, Action.RESERVE, evidence());
        login(g.sourcePrimary());
        command(g, Action.RELEASE, evidence());
        var second = race(() -> {
            login(g.requester());
            command(g, Action.DISPATCH, evidence());
        }, () -> {
            login(g.sourcePrimary());
            command(g, Action.CANCEL, evidence());
        });
        assertNotEquals(second.get(0), second.get(1));
        if (second.get(0)) {
            assertBalance(g.stock(), "3.000", "0.000", "3.000");
            assertEquals("IN_TRANSIT", transfers.get(g.transfer().id()).status());
        } else {
            assertBalance(g.stock(), "10.000", "0.000", "10.000");
            assertEquals("CANCELLED", transfers.get(g.transfer().id()).status());
        }
    }

    @Test
    void concurrentDestinationReceiptsSerializeAndRevokedAssignmentCannotReplay() throws Exception {
        var f = transferFixture("10", "3", "10");
        dispatch(f);
        Command a = quantities(f, "6");
        Command b = quantities(f, "6");
        var receipts = race(() -> {
            login(f.destinationPrimary());
            command(f, Action.RECEIVE, a);
        }, () -> {
            login(f.destinationPrimary());
            command(f, Action.RECEIVE, b);
        });
        assertNotEquals(receipts.get(0), receipts.get(1));
        login(f.destinationPrimary());
        Command committed = receipts.get(0) ? a : b;
        assertEquals(new BigDecimal("4.000"), command(f, Action.RECEIVE, committed).custody().get(0).remainingQuantity());
        jdbc.update("UPDATE warehouses SET operational_active=false WHERE id=?", f.destination());
        jdbc.update("""
                UPDATE warehouse_assignments SET ends_at=clock_timestamp(),ended_by=user_id,end_reason='Fixture revoke'
                WHERE warehouse_id=? AND ends_at IS NULL
                """, f.destination());
        assertThrows(NotFoundException.class, () -> command(f, Action.RECEIVE, committed));
        assertEquals(new BigDecimal("18.000000"), value(f.destination(), f.stock().productId()));
        assertEquals(1, auditCount(f, "RECEIVE"));
    }

    @Test
    void receiptAndResolutionOfDifferentCustodySlicesReconcileConcurrently() throws Exception {
        var f = transferFixture("100", "10", "10");
        dispatch(f);
        login(f.requester());
        var observation = new Command(UUID.randomUUID(), 1, "Verified shortage", null, "Source handover",
                null, DiscrepancyKind.SHORT, null, null, quantities(f, "2").lines());
        UUID discrepancy = command(f, Action.INVESTIGATE, observation).discrepancies().get(0).id();
        command(f, Action.PROPOSE, resolution(discrepancy, Disposition.RETURN, null));
        login(f.sourcePrimary());
        command(f, Action.CONFIRM_SOURCE, resolution(discrepancy, null, null));
        login(f.destinationPrimary());
        command(f, Action.CONFIRM_DESTINATION, resolution(discrepancy, null, null));
        assertEquals(List.of(true, true), race(() -> {
            login(f.destinationPrimary());
            command(f, Action.RECEIVE, quantities(f, "8"));
        }, () -> {
            login(f.sourcePrimary());
            command(f, Action.RESOLVE, resolution(discrepancy, null, null));
        }));
        assertEquals("RECEIVED", transfers.get(f.transfer().id()).status());
        assertBalance(f.stock(), "92.000", "0.000", "92.000");
        assertEquals(new BigDecimal("920.000000"), value(f.stock().warehouseId(), f.stock().productId()));
        assertEquals(new BigDecimal("80.000000"), value(f.destination(), f.stock().productId()));
        assertEquals(1, auditCount(f, "RECEIVE"));
        assertEquals(1, auditCount(f, "RESOLVE"));
    }

    @Test
    void failedSecondDispatchLineRollsBackAllIntermediateEffects() {
        var f = transferFixture("20", "10", "1");
        var extra = fixture(BigDecimal.ZERO, BigDecimal.ZERO, false);
        receive(new Fixture(extra.productId(), f.stock().warehouseId(), extra.orderItemId()), UUID.randomUUID(), "20", "4");
        login(f.requester());
        var result = transfers.create(new CreateRequest(f.stock().warehouseId(), f.destination(), List.of(
                new ItemRequest(f.stock().productId(), new BigDecimal("2")),
                new ItemRequest(extra.productId(), new BigDecimal("2"))), "Multiline rollback"));
        var multi = new TransferFixture(f.stock(), f.destination(), result, f.requester(), f.sourcePrimary(),
                f.destinationPrimary());
        command(multi, Action.RESERVE, evidence());
        login(f.sourcePrimary());
        var released = command(multi, Action.RELEASE, evidence());
        UUID second = released.items().get(1).productId();
        jdbc.update("UPDATE stock_balances SET valuation_state='INCOMPLETE' WHERE product_id=? AND warehouse_id=?",
                second, f.stock().warehouseId());
        login(f.requester());
        assertThrows(ConflictException.class, () -> command(multi, Action.DISPATCH, evidence()));
        var unchanged = transfers.get(result.id());
        assertEquals("RELEASED", unchanged.status());
        assertTrue(unchanged.custody().stream().allMatch(row -> row.dispatchOperationId() == null
                && row.reservedQuantity().compareTo(new BigDecimal("2")) == 0));
        assertEquals(0, auditCount(multi, "DISPATCH"));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM inventory_operations WHERE source_id=?",
                Integer.class, result.id()));
        assertBalance(f.stock(), "20.000", "2.000", "18.000");
    }

    @Test
    void opposingWarehouseTransfersConserveCompanyValue() throws Exception {
        var f = transferFixture("100", "10", "10");
        var reverseStock = new Fixture(f.stock().productId(), f.destination(), f.stock().orderItemId());
        receive(reverseStock, UUID.randomUUID(), "100", "20");
        login(f.sourcePrimary());
        var reverse = transfers.create(new CreateRequest(f.destination(), f.stock().warehouseId(),
                List.of(new ItemRequest(f.stock().productId(), new BigDecimal("10"))), "Opposite direction"));
        var r = new TransferFixture(reverseStock, f.stock().warehouseId(), reverse, f.sourcePrimary(),
                f.destinationPrimary(), f.sourcePrimary());
        login(f.requester());
        command(f, Action.RESERVE, evidence());
        login(f.sourcePrimary());
        command(f, Action.RELEASE, evidence());
        login(f.destinationPrimary());
        command(r, Action.RESERVE, evidence());
        command(r, Action.RELEASE, evidence());
        assertEquals(List.of(true, true), race(() -> {
            login(f.requester());
            command(f, Action.DISPATCH, evidence());
        }, () -> {
            login(r.sourcePrimary());
            command(r, Action.DISPATCH, evidence());
        }));
        assertEquals(List.of(true, true), race(() -> {
            login(f.destinationPrimary());
            command(f, Action.RECEIVE, quantities(f, "10"));
        }, () -> {
            login(r.destinationPrimary());
            command(r, Action.RECEIVE, quantities(r, "10"));
        }));
        assertEquals(new BigDecimal("1100.000000"), value(f.stock().warehouseId(), f.stock().productId()));
        assertEquals(new BigDecimal("1900.000000"), value(f.destination(), f.stock().productId()));
    }

    private List<Boolean> race(Runnable a, Runnable b) throws Exception {
        var barrier = new java.util.concurrent.CyclicBarrier(2);
        var workers = Executors.newFixedThreadPool(2);
        try {
            var first = workers.submit(() -> raceAttempt(barrier, a));
            var second = workers.submit(() -> raceAttempt(barrier, b));
            return List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        } finally {
            workers.shutdownNow();
        }
    }

    private static boolean raceAttempt(java.util.concurrent.CyclicBarrier barrier, Runnable action) throws Exception {
        barrier.await(5, TimeUnit.SECONDS);
        try {
            action.run();
            return true;
        } catch (ConflictException held) {
            return false;
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private record TransferFixture(Fixture stock, UUID destination, TransferResponse transfer, String requester,
                                   String sourcePrimary, String destinationPrimary) {}

    private TransferFixture transferFixture(String initial, String average, String quantity) {
        Fixture stock = fixture(new BigDecimal(initial), new BigDecimal(average), true);
        UUID destination = createWarehouse();
        String token = UUID.randomUUID().toString();
        String requester = "staff-" + token + "@test";
        String source = "source-" + token + "@test";
        String target = "destination-" + token + "@test";
        WarehouseFixture.term(jdbc, stock.warehouseId(), WarehouseFixture.account(jdbc, source, "WAREHOUSE"), true);
        WarehouseFixture.term(jdbc, stock.warehouseId(), WarehouseFixture.account(jdbc, requester, "WAREHOUSE"), false);
        WarehouseFixture.term(jdbc, destination, WarehouseFixture.account(jdbc, target, "WAREHOUSE"), true);
        login(requester);
        var transfer = transfers.create(new CreateRequest(stock.warehouseId(), destination,
                List.of(new ItemRequest(stock.productId(), new BigDecimal(quantity))), "B2 fixture"));
        return new TransferFixture(stock, destination, transfer, requester, source, target);
    }

    private void dispatch(TransferFixture f) {
        login(f.requester());
        command(f, Action.RESERVE, evidence());
        login(f.sourcePrimary());
        command(f, Action.RELEASE, evidence());
        login(f.requester());
        command(f, Action.DISPATCH, evidence());
    }

    private void login(String email) {
        WarehouseFixture.login(email, "WAREHOUSE");
    }

    private TransferResponse command(TransferFixture f, Action action, Command command) {
        return transfers.command(f.transfer().id(), action, command);
    }

    private Command evidence() {
        return new Command(UUID.randomUUID(), 1, "Isolated fixture verification", "Fixture courier", null,
                null, null, null, null, null);
    }

    private Command quantities(TransferFixture f, String quantity) {
        return new Command(UUID.randomUUID(), 1, "Isolated signed count", null, null, null, null, null, null,
                List.of(new QuantityLine(f.transfer().items().get(0).id(), new BigDecimal(quantity), null)));
    }

    private Command resolution(UUID caseId, Disposition disposition, UUID finance) {
        return new Command(UUID.randomUUID(), 1, "Isolated verified disposition evidence", null, null, caseId,
                null, disposition, finance, null);
    }

    private int auditCount(TransferFixture f, String action) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM audit_events WHERE entity_id=? AND action=?
                """, Integer.class, f.transfer().id().toString(), "STOCK_TRANSFER_" + action);
    }


    @Test
    void adjustmentReviewRequiresAnIndependentPrimaryAndCanExecuteOnlyOnce() throws Exception {
        var fixture = fixture(new BigDecimal("5.000"), new BigDecimal("2.0000"), true);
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
        var incomplete = balances.findBalances(fixture.warehouseId(), fixture.productId(), null, true).get(0);
        assertEquals("INCOMPLETE", incomplete.getValuationState());
        assertEquals(new BigDecimal("10.000000"), incomplete.getKnownValueSubtotal());
        assertThrows(ConflictException.class, () -> adjustmentReviews.approve(request));

        WarehouseFixture.login(requester, "WAREHOUSE");
        UUID stale = adjustmentReviews.request(material);
        jdbc.update("UPDATE stock_balances SET quantity=quantity+1 WHERE product_id=? AND warehouse_id=?",
                fixture.productId(), fixture.warehouseId());
        WarehouseFixture.login(primary, "WAREHOUSE");
        assertThrows(ConflictException.class, () -> adjustmentReviews.approve(stale));
        assertBalance(fixture, "7.000", "0.000", "7.000");

        var complete = fixture(new BigDecimal("5.000"), new BigDecimal("2.0000"), true);
        WarehouseFixture.term(jdbc, complete.warehouseId(), supervisor, true);
        WarehouseFixture.term(jdbc, complete.warehouseId(), member, false);
        WarehouseFixture.login(requester, "WAREHOUSE");
        UUID outbound = adjustmentReviews.request(new AdjustmentRequest(complete.productId(), complete.warehouseId(),
                new BigDecimal("5.000"), AdjustmentDirection.OUT, "Synthetic depletion"));
        WarehouseFixture.login(primary, "WAREHOUSE");
        adjustmentReviews.approve(outbound);
        assertEquals(new BigDecimal("0.000000"), value(complete.warehouseId(), complete.productId()));
        assertEquals(new BigDecimal("-10.000000"), jdbc.queryForObject("""
                SELECT carrying_value_delta FROM inventory_operations WHERE source_id=?
                """, BigDecimal.class, outbound));

        UUID newWarehouse = createWarehouse();
        WarehouseFixture.term(jdbc, newWarehouse, supervisor, true);
        WarehouseFixture.term(jdbc, newWarehouse, member, false);
        WarehouseFixture.login(requester, "WAREHOUSE");
        UUID firstBalance = adjustmentReviews.request(new AdjustmentRequest(complete.productId(), newWarehouse,
                BigDecimal.ONE, AdjustmentDirection.IN, "Synthetic first count"));
        assertTrue(balances.findBalances(newWarehouse, complete.productId(), null, true).isEmpty());
        WarehouseFixture.login(primary, "WAREHOUSE");
        adjustmentReviews.approve(firstBalance);
        assertBalance(new Fixture(complete.productId(), newWarehouse, complete.orderItemId()),
                "1.000", "0.000", "1.000");
        assertNull(value(newWarehouse, complete.productId()));
    }

    @Test
    void competingIssueAndReservationCannotBothConsumeAvailableStock() throws Exception {
        Fixture stock = fixture(new BigDecimal("10"), new BigDecimal("2"), true);
        var start = new java.util.concurrent.CyclicBarrier(2);
        var workers = Executors.newFixedThreadPool(2);
        try {
            var reserve = workers.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                try {
                    return inventory.reserveStock(stock.productId(), stock.warehouseId(), new BigDecimal("7"));
                } catch (ConflictException held) {
                    return false;
                }
            });
            var outbound = workers.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                try {
                    issue(stock, "7");
                    return true;
                } catch (ConflictException held) {
                    return false;
                }
            });
            boolean reserved = reserve.get(10, TimeUnit.SECONDS);
            assertNotEquals(reserved, outbound.get(10, TimeUnit.SECONDS));
            assertBalance(stock, reserved ? "10.000" : "3.000", reserved ? "7.000" : "0.000", "3.000");
            assertEquals(new BigDecimal(reserved ? "20.000000" : "6.000000"), value(stock.warehouseId(), stock.productId()));
            assertEquals(1, journalCount(stock));
        } finally {
            workers.shutdownNow();
        }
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
                    avg_cost, avg_cost_known, reserved_qty, valuation_state, known_value
                )
                VALUES (?, ?, ?, ?, now(), ?, ?, 0, ?, ?)
                """, UUID.randomUUID(), productId, warehouseId, quantity, averageCost,
                quantity.signum() > 0 && costKnown,
                quantity.signum() == 0 ? "EMPTY" : costKnown ? "KNOWN" : "INCOMPLETE",
                quantity.multiply(averageCost));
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
