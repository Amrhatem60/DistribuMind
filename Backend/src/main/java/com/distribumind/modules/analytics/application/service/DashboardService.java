package com.distribumind.modules.analytics.application.service;

import java.time.LocalDate;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.distribumind.modules.analytics.presentation.dto.DashboardDtos.DashboardResponse;

@Service
public class DashboardService {
    private final JdbcTemplate jdbc;

    public DashboardService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public DashboardResponse summarize(LocalDate from, LocalDate to, java.util.UUID warehouseId) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "A valid from/to reporting period is required.");
        }

        long activeProducts = count("SELECT COUNT(*) FROM products WHERE status = 'ACTIVE'");
        long activeSuppliers = count("SELECT COUNT(*) FROM suppliers WHERE active = TRUE");
        long activeCustomers = count("SELECT COUNT(*) FROM customers WHERE is_active = TRUE");
        long activeWarehouses = count("SELECT COUNT(*) FROM warehouses WHERE active = TRUE");
        long openPurchaseOrders = count("""
                SELECT COUNT(*) FROM purchase_orders WHERE status IN ('SUBMITTED', 'APPROVED', 'PARTIALLY_RECEIVED')
                """);
        Long lowStock = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM inventory_reorder_levels r
                LEFT JOIN stock_balances b
                  ON b.product_id = r.product_id AND b.warehouse_id = r.warehouse_id
                WHERE GREATEST(COALESCE(b.quantity, 0) - COALESCE(b.reserved_qty, 0), 0) <= r.reorder_level
                  AND (CAST(? AS UUID) IS NULL OR r.warehouse_id = ?)
                """, Long.class, warehouseId, warehouseId);
        Long purchaseOrdersInPeriod = jdbc.queryForObject("""
                SELECT COUNT(*) FROM purchase_orders
                WHERE order_date BETWEEN ? AND ?
                """, Long.class, java.sql.Date.valueOf(from), java.sql.Date.valueOf(to));
        Long receiptsInPeriod = jdbc.queryForObject("""
                SELECT COUNT(*) FROM goods_receipts
                WHERE received_date BETWEEN ? AND ?
                  AND (CAST(? AS UUID) IS NULL OR warehouse_id = ?)
                """, Long.class, java.sql.Date.valueOf(from), java.sql.Date.valueOf(to), warehouseId, warehouseId);

        record Invoicing(java.math.BigDecimal total, long count) {}
        Invoicing sales = jdbc.queryForObject("""
                SELECT COALESCE(SUM(invoice.total_amount), 0) AS total, COUNT(*) AS count
                FROM invoices invoice LEFT JOIN sales_orders sale ON sale.id = invoice.sales_order_id
                WHERE invoice.issue_date BETWEEN ? AND ?
                  AND invoice.status IN ('ISSUED', 'UNPAID', 'PARTIALLY_PAID', 'PAID', 'OVERDUE')
                  AND (CAST(? AS UUID) IS NULL OR sale.warehouse_id = ?)
                """, (rs, row) -> new Invoicing(rs.getBigDecimal("total"), rs.getLong("count")),
                from, to, warehouseId, warehouseId);
        record Delivery(long delivered, long onTime) {}
        Delivery deliveries = jdbc.queryForObject("""
                SELECT COUNT(*) AS delivered,
                    COUNT(*) FILTER (WHERE (stop.delivered_at AT TIME ZONE 'Africa/Cairo')::date <= plan.planned_date) AS on_time
                FROM delivery_stops stop JOIN delivery_plans plan ON stop.plan_id = plan.id
                JOIN sales_orders sale ON sale.id = stop.sales_order_id
                WHERE stop.status = 'DELIVERED' AND plan.status = 'COMPLETED' AND stop.delivered_at IS NOT NULL
                  AND plan.planned_date BETWEEN ? AND ?
                  AND (CAST(? AS UUID) IS NULL OR sale.warehouse_id = ?)
                """, (rs, row) -> new Delivery(rs.getLong("delivered"), rs.getLong("on_time")),
                from, to, warehouseId, warehouseId);
        java.math.BigDecimal onTime = deliveries.delivered() == 0 ? null
                : java.math.BigDecimal.valueOf(deliveries.onTime()).movePointRight(2)
                .divide(java.math.BigDecimal.valueOf(deliveries.delivered()), 2, java.math.RoundingMode.HALF_UP);

        return new DashboardResponse(from, to, activeProducts, activeSuppliers, activeCustomers,
                activeWarehouses, openPurchaseOrders, lowStock == null ? 0 : lowStock,
                purchaseOrdersInPeriod == null ? 0 : purchaseOrdersInPeriod,
                receiptsInPeriod == null ? 0 : receiptsInPeriod,
                true, "Invoiced sales use issued invoice totals after line discounts and before return credits.",
                sales.total(), sales.count(), deliveries.delivered(), onTime);
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }
}

