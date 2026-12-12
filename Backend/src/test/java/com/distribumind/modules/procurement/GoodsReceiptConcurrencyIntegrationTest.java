package com.distribumind.modules.procurement;

import org.junit.jupiter.api.extension.RegisterExtension;
import com.distribumind.shared.integration.DisposablePostgres;

import com.distribumind.shared.integration.WarehouseFixture;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.application.service.CurrentUserService;
import com.distribumind.modules.inventory.application.service.InventoryService;
import com.distribumind.modules.procurement.application.service.receiving.GoodsReceiptService;
import com.distribumind.modules.procurement.presentation.dto.receiving.GoodsReceiptRequests.GoodsReceiptRequest;
import com.distribumind.modules.procurement.presentation.dto.receiving.GoodsReceiptRequests.ReceiptLineRequest;
import com.distribumind.modules.warehouses.application.service.WarehouseService;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.settings.SystemSettingsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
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
        com.distribumind.modules.procurement.application.service.ReceivingPlanService.class,
        com.distribumind.modules.procurement.application.service.ReplacementCommitments.class,

        GoodsReceiptService.class,
        InventoryService.class, com.distribumind.modules.inventory.application.service.InventoryPosting.class,
        AuditService.class,
        WarehouseService.class,
        CurrentUserService.class,
        SystemSettingsService.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class GoodsReceiptConcurrencyIntegrationTest {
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
    private GoodsReceiptService receipts;

    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactions;

    @Test
    void postingSecondDraftRechecksTheRemainingPurchaseOrderQuantity() throws Exception {
        Fixture fixture = fixture(new BigDecimal("10.000"));
        UUID first = createDraft(fixture, "6.000");
        Thread.sleep(3);
        UUID second = createDraft(fixture, "6.000");

        receipts.post(first);

        assertThrows(ConflictException.class, () -> receipts.post(second));
        assertEquals(new BigDecimal("6.000"), stockQuantity(fixture));
    }

    @Test
    void postingTracksPhysicalReceiptsAndOnlyStocksAcceptedUnits() {
        Fixture fixture = fixture(new BigDecimal("10.000"));
        UUID first = createDraft(fixture, "6.000", "4.000");
        receipts.post(first);

        assertEquals("PARTIALLY_RECEIVED", orderStatus(fixture));
        assertEquals(new BigDecimal("4.000"), stockQuantity(fixture));

        UUID finalReceipt = createDraft(fixture, "4.000", "0.000");
        receipts.post(finalReceipt);

        assertEquals("RECEIVED", orderStatus(fixture));
        assertEquals(new BigDecimal("4.000"), stockQuantity(fixture));
        assertThrows(ConflictException.class, () -> receipts.post(finalReceipt));
    }

    @Test
    void concurrentDraftPostsCannotExceedThePurchaseOrderQuantity() throws Exception {
        Fixture fixture = fixture(new BigDecimal("10.000"));
        UUID first = createDraft(fixture, "6.000");
        Thread.sleep(3);
        UUID second = createDraft(fixture, "6.000");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);

        try {
            var firstPost = executor.submit(() -> tryPost(first, ready, start));
            var secondPost = executor.submit(() -> tryPost(second, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            int postedCount = (firstPost.get(10, TimeUnit.SECONDS) ? 1 : 0)
                    + (secondPost.get(10, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, postedCount);
            assertEquals(new BigDecimal("6.000"), stockQuantity(fixture));
            assertEquals(new BigDecimal("6.000000"), jdbc.queryForObject("""
                    SELECT known_value FROM stock_balances WHERE warehouse_id=? AND product_id=?
                    """, BigDecimal.class, fixture.warehouseId(), fixture.productId()));
            assertEquals(1, jdbc.queryForObject("""
                    SELECT count(*) FROM inventory_operations WHERE event='GOODS_RECEIPT' AND source_id IN (?,?)
                    """, Integer.class, first, second));
            assertEquals(1, jdbc.queryForObject("""
                    SELECT count(*) FROM audit_events WHERE action='GOODS_RECEIPT_POSTED' AND entity_id IN (?,?)
                    """, Integer.class, first.toString(), second.toString()));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT count(*) FROM goods_receipts WHERE purchase_order_id = ? AND status = 'POSTED'",
                    Integer.class,
                    fixture.purchaseOrderId()
            ));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void postingWaitsForCommittedAssignmentRevocationAndLeavesNoEffects() throws Exception {
        Fixture fixture = fixture(new BigDecimal("10"));
        UUID receipt = createDraft(fixture, "5");
        var held = new CountDownLatch(1);
        var posting = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var revoke = executor.submit(() -> new org.springframework.transaction.support.TransactionTemplate(transactions)
                    .executeWithoutResult(status -> {
                        jdbc.update("UPDATE warehouses SET operational_active=false WHERE id=?", fixture.warehouseId());
                        jdbc.update("""
                                UPDATE warehouse_assignments
                                SET ends_at=clock_timestamp(),ended_by=user_id,end_reason='Isolated revocation fixture'
                                WHERE warehouse_id=? AND ends_at IS NULL
                                """, fixture.warehouseId());
                        held.countDown();
                        try {
                            assertTrue(release.await(10, TimeUnit.SECONDS));
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException(e);
                        }
                    }));
            assertTrue(held.await(5, TimeUnit.SECONDS));
            var post = executor.submit(() -> {
                WarehouseFixture.login(staffEmail, "WAREHOUSE");
                posting.countDown();
                assertThrows(com.distribumind.shared.exception.NotFoundException.class, () -> receipts.post(receipt));
                return null;
            });
            assertTrue(posting.await(5, TimeUnit.SECONDS));
            assertThrows(java.util.concurrent.TimeoutException.class, () -> post.get(200, TimeUnit.MILLISECONDS));
            release.countDown();
            revoke.get(10, TimeUnit.SECONDS);
            post.get(10, TimeUnit.SECONDS);
            assertEquals("DRAFT", jdbc.queryForObject("SELECT status FROM goods_receipts WHERE id=?", String.class, receipt));
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM inventory_operations WHERE source_id=?",
                    Integer.class, receipt));
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM stock_movements WHERE reference_id=?",
                    Integer.class, receipt));
            assertEquals(0, jdbc.queryForObject("""
                    SELECT count(*) FROM audit_events WHERE action='GOODS_RECEIPT_POSTED' AND entity_id=?
                    """, Integer.class, receipt.toString()));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    private boolean tryPost(UUID receiptId, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        WarehouseFixture.login(staffEmail,"WAREHOUSE");
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start concurrent receipt posts");
        }
        try {
            receipts.post(receiptId);
            return true;
        } catch (ConflictException expected) {
            return false;
        }
    }

    private UUID createDraft(Fixture fixture, String quantity) {
        return createDraft(fixture, quantity, quantity);
    }

    private UUID createDraft(Fixture fixture, String quantity, String acceptedQuantity) {
        var created = receipts.create(new GoodsReceiptRequest(
                fixture.purchaseOrderId(),
                LocalDate.now(),
                fixture.warehouseId(),
                null,
                java.util.List.of(new ReceiptLineRequest(
                        fixture.purchaseOrderItemId(),
                        new BigDecimal(quantity),
                        new BigDecimal(acceptedQuantity)
                ))
        ));
        return created.id();
    }

    private String orderStatus(Fixture fixture) {
        return jdbc.queryForObject("SELECT status FROM purchase_orders WHERE id = ?",
                String.class, fixture.purchaseOrderId());
    }

    private String staffEmail;
    private Fixture fixture(BigDecimal orderedQuantity) {
        UUID suffix = UUID.randomUUID();
        UUID unitId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID supplierId = UUID.randomUUID();
        UUID warehouseId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID orderItemId = UUID.randomUUID();

        jdbc.update("INSERT INTO units(id, code, name, allows_decimal) VALUES (?, ?, 'Each', true)",
                unitId, "U-" + suffix.toString().substring(0, 8));
        jdbc.update("INSERT INTO categories(id, name) VALUES (?, ?)",
                categoryId, "Category-" + suffix);
        jdbc.update("""
                INSERT INTO products(id, name, sku, category_id, unit_id)
                VALUES (?, ?, ?, ?, ?)
                """, productId, "Product-" + suffix, "SKU-" + suffix, categoryId, unitId);
        jdbc.update("""
                INSERT INTO suppliers(id, name) VALUES (?, ?)
                """, supplierId, "Supplier-" + suffix);
        jdbc.update("""
                INSERT INTO warehouses(id, code, name, address, active, created_at, updated_at)
                VALUES (?, ?, ?, 'Test address', true, now(), now())
                """, warehouseId, "W-" + suffix.toString().substring(0, 8), "Warehouse-" + suffix);
        jdbc.update("""
                INSERT INTO purchase_orders(
                    id, po_number, supplier_id, order_date, status, subtotal, created_at, updated_at
                )
                VALUES (?, ?, ?, current_date, 'APPROVED', 0, now(), now())
                """, orderId, "PO-" + suffix, supplierId);
        jdbc.update("""
                INSERT INTO purchase_order_items(
                    id, purchase_order_id, product_id, quantity, unit_cost, line_total
                )
                VALUES (?, ?, ?, ?, 1.0000, ?)
                """, orderItemId, orderId, productId, orderedQuantity, orderedQuantity);

        staffEmail = suffix+"@receiving.test";
        UUID worker=WarehouseFixture.account(jdbc,staffEmail,"WAREHOUSE");
        WarehouseFixture.term(jdbc,warehouseId,worker,true);
        WarehouseFixture.login(staffEmail,"WAREHOUSE");
        UUID plan=UUID.randomUUID();
        jdbc.update("INSERT INTO receiving_plans(id,purchase_order_id,reason,state) VALUES (?,?,'Fixture','ACTIVE')",plan,orderId);
        jdbc.update("INSERT INTO receiving_allocations VALUES (?,?,?,?)",plan,orderItemId,warehouseId,orderedQuantity);
        return new Fixture(orderId, orderItemId, warehouseId, productId);
    }

    private BigDecimal stockQuantity(Fixture fixture) {
        BigDecimal quantity = jdbc.queryForObject("""
                SELECT quantity
                FROM stock_balances
                WHERE product_id = ? AND warehouse_id = ?
                """, BigDecimal.class, fixture.productId(), fixture.warehouseId());
        return quantity == null ? BigDecimal.ZERO : quantity;
    }

    private record Fixture(
            UUID purchaseOrderId,
            UUID purchaseOrderItemId,
            UUID warehouseId,
            UUID productId
    ) {
    }
}
