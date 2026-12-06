package com.distribumind.modules.sales.infrastructure.persistence;

import static com.distribumind.modules.sales.presentation.dto.SalesOrderDtos.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class SalesOrderRepository {
    private static final RowMapper<OrderSummary> ORDER = (rs, row) -> new OrderSummary(
            rs.getObject("id", UUID.class), rs.getString("order_number"),
            rs.getObject("customer_id", UUID.class), rs.getObject("warehouse_id", UUID.class),
            rs.getObject("order_date", java.time.LocalDate.class), rs.getObject("required_date", java.time.LocalDate.class),
            PaymentType.valueOf(rs.getString("payment_type")), rs.getString("status"),
            rs.getBigDecimal("subtotal"), rs.getBigDecimal("discount_total"), rs.getBigDecimal("total_amount"));

    private final JdbcTemplate jdbc;

    public SalesOrderRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<OrderSummary> find(UUID id, boolean lock) {
        String suffix = lock ? " FOR UPDATE" : "";
        return jdbc.query("SELECT * FROM sales_orders WHERE id = ?" + suffix, ORDER, id).stream().findFirst();
    }

    public List<OrderSummary> list(List<UUID> customerIds, int page, int size, boolean fulfilmentQueue) {
        if (customerIds != null && customerIds.isEmpty()) return List.of();
        if (customerIds == null) {
            return jdbc.query("""
                    SELECT * FROM sales_orders
                    WHERE (NOT ? OR status IN ('CONFIRMED', 'PARTIALLY_FULFILLED', 'FULFILLED'))
                    ORDER BY created_at DESC, id LIMIT ? OFFSET ?
                    """, ORDER, fulfilmentQueue, size, (long) page * size);
        }
        return new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc).query("""
                SELECT * FROM sales_orders WHERE customer_id IN (:customerIds)
                AND (NOT :queue OR status IN ('CONFIRMED', 'PARTIALLY_FULFILLED', 'FULFILLED'))
                ORDER BY created_at DESC, id LIMIT :size OFFSET :offset
                """, java.util.Map.of("customerIds", customerIds, "size", size, "offset", (long) page * size,
                "queue", fulfilmentQueue), ORDER);
    }

    public List<OrderLine> items(UUID orderId) {
        return jdbc.query("""
                SELECT * FROM sales_order_items WHERE sales_order_id = ? ORDER BY product_id, id
                """, (rs, row) -> new OrderLine(rs.getObject("id", UUID.class),
                rs.getObject("product_id", UUID.class), rs.getObject("price_list_id", UUID.class),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"), rs.getBigDecimal("discount"),
                rs.getBigDecimal("line_total"), rs.getBigDecimal("reserved_qty"),
                rs.getBigDecimal("fulfilled_qty")), orderId);
    }

    public void create(OrderSummary order, UUID salesRepId) {
        jdbc.update("""
                INSERT INTO sales_orders (id, order_number, customer_id, sales_rep_id, warehouse_id,
                    order_date, required_date, payment_type, status, subtotal, discount_total, total_amount)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?)
                """, order.id(), order.orderNumber(), order.customerId(), salesRepId, order.warehouseId(),
                order.orderDate(), order.requiredDate(), order.paymentType().name(), order.subtotal(),
                order.discountTotal(), order.totalAmount());
    }

    public void updateDraft(OrderSummary order, UUID salesRepId) {
        jdbc.update("""
                UPDATE sales_orders SET customer_id = ?, sales_rep_id = ?, warehouse_id = ?, order_date = ?,
                    required_date = ?, payment_type = ?, subtotal = ?, discount_total = ?, total_amount = ?,
                    version = version + 1, updated_at = now()
                WHERE id = ?
                """, order.customerId(), salesRepId, order.warehouseId(), order.orderDate(), order.requiredDate(),
                order.paymentType().name(), order.subtotal(), order.discountTotal(), order.totalAmount(), order.id());
    }

    public void replaceItems(UUID order, List<OrderLine> items) {
        jdbc.update("DELETE FROM sales_order_items WHERE sales_order_id = ?", order);
        for (OrderLine line : items) {
            jdbc.update("""
                    INSERT INTO sales_order_items (id, sales_order_id, product_id, price_list_id,
                        quantity, unit_price, discount, line_total)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, line.id(), order, line.productId(), line.priceListId(), line.quantity(),
                    line.unitPrice(), line.discount(), line.lineTotal());
        }
    }

    public void transition(UUID id, String status) {
        jdbc.update("""
                UPDATE sales_orders SET status = ?, updated_at = now(), version = version + 1 WHERE id = ?
                """, status, id);
    }

    public void creditOverride(OrderSummary order, UUID manager, BigDecimal limit, BigDecimal required, String reason) {
        jdbc.update("""
                INSERT INTO credit_overrides (customer_id, sales_order_id, approved_by, previous_limit, override_limit, reason)
                VALUES (?, ?, ?, ?, ?, ?)
                """, order.customerId(), order.id(), manager, limit, required, reason);
    }
}
