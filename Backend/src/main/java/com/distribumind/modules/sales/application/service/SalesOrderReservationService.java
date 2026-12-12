package com.distribumind.modules.sales.application.service;

import com.distribumind.modules.inventory.api.InventoryFacade;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class SalesOrderReservationService {
    private final JdbcTemplate jdbc;
    private final InventoryFacade inventory;

    public SalesOrderReservationService(JdbcTemplate jdbc, InventoryFacade inventory) {
        this.jdbc = jdbc;
        this.inventory = inventory;
    }

    public void lockPools(UUID orderId, List<InventoryFacade.StockKey> keys) {
        lockOrderItems(orderId);
        inventory.lockStock(keys);
    }

    void lockOrderItems(UUID orderId) {
        jdbc.queryForList("""
                SELECT id FROM sales_order_items WHERE sales_order_id=? ORDER BY product_id,id FOR UPDATE
                """, UUID.class, orderId);
    }

    public boolean reserveOrderItem(UUID orderItemId, BigDecimal quantity) {
        return reserveOrderItem(UUID.randomUUID(), orderItemId, quantity);
    }

    public boolean reserveOrderItem(UUID command, UUID orderItemId, BigDecimal quantity) {
        validateQuantity(quantity);
        OrderItem item = findForUpdate(orderItemId);
        if (quantity.compareTo(item.quantity().subtract(item.reservedQuantity())) > 0) {
            throw new ConflictException("Reservation exceeds the order item's unreserved quantity");
        }

        if (!inventory.reserveStock(command, orderItemId, item.productId(), item.warehouseId(), quantity)) {
            return false;
        }

        int updated = jdbc.update("""
                UPDATE sales_order_items
                SET reserved_qty = reserved_qty + ?
                WHERE id = ? AND reserved_qty + ? <= quantity
                """, quantity, orderItemId, quantity);
        if (updated != 1) {
            throw new ConflictException("Order item reservation changed concurrently");
        }
        return true;
    }

    public void releaseOrderItem(UUID orderItemId, BigDecimal quantity) {
        releaseOrderItem(UUID.randomUUID(), orderItemId, quantity);
    }

    public void releaseOrderItem(UUID command, UUID orderItemId, BigDecimal quantity) {
        validateQuantity(quantity);
        OrderItem item = findForUpdate(orderItemId);
        if (quantity.compareTo(item.reservedQuantity()) > 0) {
            throw new ConflictException("Cannot release more than the order item's reserved quantity");
        }

        if (!inventory.releaseReservation(command, orderItemId, item.productId(), item.warehouseId(), quantity)) {
            return;
        }
        int updated = jdbc.update("""
                UPDATE sales_order_items
                SET reserved_qty = reserved_qty - ?
                WHERE id = ? AND reserved_qty >= ?
                """, quantity, orderItemId, quantity);
        if (updated != 1) {
            throw new ConflictException("Order item reservation changed concurrently");
        }
    }

    private OrderItem findForUpdate(UUID orderItemId) {
        return jdbc.query("""
                SELECT soi.product_id, so.warehouse_id, soi.quantity, soi.reserved_qty
                FROM sales_order_items soi
                JOIN sales_orders so ON so.id = soi.sales_order_id
                WHERE soi.id = ?
                FOR UPDATE OF soi
                """, (rs, rowNum) -> mapOrderItem(rs), orderItemId)
                .stream()
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Sales order item not found"));
    }

    private OrderItem mapOrderItem(ResultSet rs) throws SQLException {
        UUID warehouseId = rs.getObject("warehouse_id", UUID.class);
        if (warehouseId == null) {
            throw new ConflictException("Sales order must have a warehouse before reserving stock");
        }
        return new OrderItem(
                rs.getObject("product_id", UUID.class),
                warehouseId,
                rs.getBigDecimal("quantity"),
                rs.getBigDecimal("reserved_qty")
        );
    }

    private void validateQuantity(BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0 || quantity.scale() > 3) {
            throw new ConflictException(
                    "Reservation quantity must be positive with at most 3 decimal places"
            );
        }
    }

    private record OrderItem(
            UUID productId,
            UUID warehouseId,
            BigDecimal quantity,
            BigDecimal reservedQuantity
    ) {
    }
}
