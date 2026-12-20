package com.distribumind.modules.planning.application.service;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;

import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.modules.planning.presentation.dto.PlanningDtos.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;

@Service
public class PlanningService {
    private final WarehouseAccess access;
    private final JdbcTemplate jdbc;
    public PlanningService(WarehouseAccess access, JdbcTemplate jdbc) {
        this.access = access; this.jdbc = jdbc; }

    @Transactional
    public ReorderLevelResponse saveReorderLevel(ReorderLevelRequest request) {
        if (request.productId() == null || request.warehouseId() == null || request.reorderLevel() == null || request.reorderLevel().signum() < 0)
            throw new ConflictException("productId, warehouseId and a non-negative reorderLevel are required");
        if (request.targetQuantity() != null && request.targetQuantity().compareTo(request.reorderLevel()) < 0)
            throw new ConflictException("Target quantity must be at least the reorder level");
        access.requireOperation(request.warehouseId(),"WAREHOUSE");
        if (jdbc.queryForObject("select count(*) from products where id=? and status='ACTIVE'", Integer.class, request.productId()) == 0)
            throw new NotFoundException("Active product not found");
        if (jdbc.queryForObject("select count(*) from warehouses where id=? and active=true", Integer.class, request.warehouseId()) == 0)
            throw new NotFoundException("Active warehouse not found");
        jdbc.update("""
            INSERT INTO inventory_reorder_levels(id,product_id,warehouse_id,reorder_level,target_quantity,updated_at)
            VALUES(?,?,?,?,?,now()) ON CONFLICT(product_id,warehouse_id)
            DO UPDATE SET reorder_level=EXCLUDED.reorder_level, target_quantity=EXCLUDED.target_quantity, updated_at=now()
            """, UUID.randomUUID(), request.productId(), request.warehouseId(), request.reorderLevel(), request.targetQuantity());
        return getReorderLevels(request.productId(), request.warehouseId()).get(0);
    }

    @Transactional(readOnly = true)
    public List<ReorderLevelResponse> getReorderLevels(UUID productId, UUID warehouseId) {
        return jdbc.query("""
            SELECT r.product_id,r.warehouse_id,r.reorder_level,r.target_quantity,COALESCE(b.quantity,0) on_hand,
                   COALESCE(b.quantity-b.reserved_qty,0) available
            FROM inventory_reorder_levels r
            LEFT JOIN stock_balances b ON b.product_id=r.product_id AND b.warehouse_id=r.warehouse_id
            WHERE (CAST(? AS UUID) IS NULL OR r.product_id=?) AND (CAST(? AS UUID) IS NULL OR r.warehouse_id=?) AND (? OR EXISTS (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=r.warehouse_id))
            ORDER BY r.warehouse_id,r.product_id
            """, (rs, n) -> reorderLevel(rs),
            productId, productId, warehouseId, warehouseId,(access.hasRole("MANAGER") || access.hasRole("SUPER_ADMIN")),access.actor());
    }

    @Transactional(readOnly = true)
    public List<ReorderLevelResponse> lowStockAlerts(UUID warehouseId) {
        return getReorderLevels(null, warehouseId).stream().filter(ReorderLevelResponse::lowStock).toList();
    }

    private ReorderLevelResponse reorderLevel(ResultSet row) throws SQLException {
        BigDecimal available = row.getBigDecimal("available");
        BigDecimal reorder = row.getBigDecimal("reorder_level");
        BigDecimal target = row.getBigDecimal("target_quantity");
        boolean low = available.compareTo(reorder) <= 0;
        BigDecimal suggested = target == null ? null : low ? target.subtract(available).max(BigDecimal.ZERO) : BigDecimal.ZERO;
        return new ReorderLevelResponse(row.getObject("product_id", UUID.class), row.getObject("warehouse_id", UUID.class),
                reorder, row.getBigDecimal("on_hand"), low, available, target, suggested);
    }

    @Transactional(readOnly = true)
    public List<DemandPlanRow> demandPlan(LocalDate from, LocalDate to, int coverageDays, UUID warehouseId) {
        return demandPlan(from,to,coverageDays,warehouseId,null);
    }

    @Transactional(readOnly = true)
    public List<DemandPlanRow> demandPlan(LocalDate from, LocalDate to, int coverageDays, UUID warehouseId, Integer limit) {
        if (from == null || to == null || to.isBefore(from) || coverageDays < 1 || coverageDays > 365
                || java.time.temporal.ChronoUnit.DAYS.between(from,to) > 366) {
            throw new ConflictException("Provide a reporting period of up to 367 days and coverage days between 1 and 365");
        }
        int days = Math.toIntExact(java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1);
        return jdbc.query("""
            WITH demand AS (
              SELECT sm.product_id,sm.warehouse_id,SUM(ABS(sm.quantity_delta)) total_demand
              FROM stock_movements sm
              WHERE sm.movement_type='ISSUE_OUT' AND sm.created_at >= (?::date::timestamp AT TIME ZONE 'Africa/Cairo')
                AND sm.created_at < ((?::date + 1)::timestamp AT TIME ZONE 'Africa/Cairo')
                AND (CAST(? AS UUID) IS NULL OR sm.warehouse_id=?) AND (? OR EXISTS (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=sm.warehouse_id))
              GROUP BY sm.product_id,sm.warehouse_id
            ), invoiced AS (
              SELECT line.product_id, sale.warehouse_id, SUM(line.quantity) invoiced_units
              FROM invoice_items line JOIN invoices invoice ON invoice.id = line.invoice_id
              JOIN sales_orders sale ON sale.id = invoice.sales_order_id
              WHERE invoice.issue_date BETWEEN ? AND ?
                AND invoice.status IN ('ISSUED','UNPAID','PARTIALLY_PAID','PAID','OVERDUE')
                AND (CAST(? AS UUID) IS NULL OR sale.warehouse_id=?) AND (? OR EXISTS (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=sale.warehouse_id))
              GROUP BY line.product_id, sale.warehouse_id
            ), product_warehouse AS (
              SELECT product_id, warehouse_id FROM demand
              UNION SELECT product_id, warehouse_id FROM invoiced
            )
            SELECT pairs.product_id,p.name product_name,pairs.warehouse_id,w.name warehouse_name,
              COALESCE(d.total_demand, 0) total_demand, COALESCE(i.invoiced_units, 0) invoiced_units,
              COALESCE(b.quantity,0) on_hand, COALESCE(b.quantity-b.reserved_qty,0) available
            FROM product_warehouse pairs JOIN products p ON p.id=pairs.product_id JOIN warehouses w ON w.id=pairs.warehouse_id
            LEFT JOIN stock_balances b USING (product_id, warehouse_id)
            LEFT JOIN demand d ON d.product_id=pairs.product_id AND d.warehouse_id=pairs.warehouse_id
            LEFT JOIN invoiced i ON i.product_id=pairs.product_id AND i.warehouse_id=pairs.warehouse_id
            ORDER BY p.name,w.name,p.id,w.id LIMIT ?
            """, (rs,n) -> {
                BigDecimal total = rs.getBigDecimal("total_demand");
                BigDecimal average = total.divide(BigDecimal.valueOf(days), 3, RoundingMode.HALF_UP);
                BigDecimal onHand = rs.getBigDecimal("on_hand");
                BigDecimal suggested = average.multiply(BigDecimal.valueOf(coverageDays)).subtract(rs.getBigDecimal("available")).max(BigDecimal.ZERO).setScale(3,RoundingMode.HALF_UP);
                return new DemandPlanRow(rs.getObject("product_id",UUID.class),rs.getString("product_name"),rs.getObject("warehouse_id",UUID.class),
                    rs.getString("warehouse_name"),total,average,onHand,suggested,from,to,coverageDays,
                    "ISSUE_OUT stock movements are a demand proxy. Invoiced units are reported separately.",
                    rs.getBigDecimal("invoiced_units"));
            }, from, to, warehouseId, warehouseId,(access.hasRole("MANAGER") || access.hasRole("SUPER_ADMIN")),access.actor(),from,to,warehouseId,warehouseId,(access.hasRole("MANAGER") || access.hasRole("SUPER_ADMIN")),access.actor(),limit);
    }
}
