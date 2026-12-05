package com.distribumind.modules.planning.application.service;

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
    private final JdbcTemplate jdbc;
    public PlanningService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public ReorderLevelResponse saveReorderLevel(ReorderLevelRequest request) {
        if (request.productId() == null || request.warehouseId() == null || request.reorderLevel() == null || request.reorderLevel().signum() < 0)
            throw new ConflictException("productId, warehouseId and a non-negative reorderLevel are required");
        if (jdbc.queryForObject("select count(*) from products where id=? and status='ACTIVE'", Integer.class, request.productId()) == 0)
            throw new NotFoundException("Active product not found");
        if (jdbc.queryForObject("select count(*) from warehouses where id=? and active=true", Integer.class, request.warehouseId()) == 0)
            throw new NotFoundException("Active warehouse not found");
        jdbc.update("""
            INSERT INTO inventory_reorder_levels(id,product_id,warehouse_id,reorder_level,updated_at)
            VALUES(?,?,?,?,now()) ON CONFLICT(product_id,warehouse_id)
            DO UPDATE SET reorder_level=EXCLUDED.reorder_level, updated_at=now()
            """, UUID.randomUUID(), request.productId(), request.warehouseId(), request.reorderLevel());
        return getReorderLevels(request.productId(), request.warehouseId()).get(0);
    }

    @Transactional(readOnly = true)
    public List<ReorderLevelResponse> getReorderLevels(UUID productId, UUID warehouseId) {
        return jdbc.query("""
            SELECT r.product_id,r.warehouse_id,r.reorder_level,COALESCE(b.quantity,0) on_hand,
                   COALESCE(b.quantity,0) <= r.reorder_level low_stock
            FROM inventory_reorder_levels r
            LEFT JOIN stock_balances b ON b.product_id=r.product_id AND b.warehouse_id=r.warehouse_id
            WHERE (CAST(? AS UUID) IS NULL OR r.product_id=?) AND (CAST(? AS UUID) IS NULL OR r.warehouse_id=?)
            ORDER BY r.warehouse_id,r.product_id
            """, (rs, n) -> new ReorderLevelResponse(rs.getObject("product_id", UUID.class), rs.getObject("warehouse_id", UUID.class),
                rs.getBigDecimal("reorder_level"), rs.getBigDecimal("on_hand"), rs.getBoolean("low_stock")),
            productId, productId, warehouseId, warehouseId);
    }

    @Transactional(readOnly = true)
    public List<ReorderLevelResponse> lowStockAlerts(UUID warehouseId) {
        return jdbc.query("""
            SELECT r.product_id,r.warehouse_id,r.reorder_level,COALESCE(b.quantity,0) on_hand,true low_stock
            FROM inventory_reorder_levels r LEFT JOIN stock_balances b
              ON b.product_id=r.product_id AND b.warehouse_id=r.warehouse_id
            WHERE COALESCE(b.quantity,0) <= r.reorder_level AND (CAST(? AS UUID) IS NULL OR r.warehouse_id=?)
            ORDER BY r.warehouse_id,r.product_id
            """, (rs,n) -> new ReorderLevelResponse(rs.getObject("product_id",UUID.class),rs.getObject("warehouse_id",UUID.class),
                rs.getBigDecimal("reorder_level"),rs.getBigDecimal("on_hand"),true), warehouseId, warehouseId);
    }

    @Transactional(readOnly = true)
    public List<DemandPlanRow> demandPlan(LocalDate from, LocalDate to, int coverageDays, UUID warehouseId) {
        if (from == null || to == null || to.isBefore(from) || coverageDays < 1 || coverageDays > 365)
            throw new ConflictException("Provide a valid from/to range and coverageDays between 1 and 365");
        int days = Math.toIntExact(java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1);
        return jdbc.query("""
            WITH demand AS (
              SELECT sm.product_id,sm.warehouse_id,SUM(ABS(sm.quantity_delta)) total_demand
              FROM stock_movements sm
              WHERE sm.movement_type='ISSUE_OUT' AND sm.created_at >= ?::date
                AND sm.created_at < (?::date + INTERVAL '1 day')
                AND (CAST(? AS UUID) IS NULL OR sm.warehouse_id=?)
              GROUP BY sm.product_id,sm.warehouse_id
            )
            SELECT d.product_id,p.name product_name,d.warehouse_id,w.name warehouse_name,d.total_demand,
              COALESCE(b.quantity,0) on_hand
            FROM demand d JOIN products p ON p.id=d.product_id JOIN warehouses w ON w.id=d.warehouse_id
            LEFT JOIN stock_balances b ON b.product_id=d.product_id AND b.warehouse_id=d.warehouse_id
            ORDER BY p.name,w.name
            """, (rs,n) -> {
                BigDecimal total = rs.getBigDecimal("total_demand");
                BigDecimal average = total.divide(BigDecimal.valueOf(days), 3, RoundingMode.HALF_UP);
                BigDecimal onHand = rs.getBigDecimal("on_hand");
                BigDecimal suggested = average.multiply(BigDecimal.valueOf(coverageDays)).subtract(onHand).max(BigDecimal.ZERO).setScale(3,RoundingMode.HALF_UP);
                return new DemandPlanRow(rs.getObject("product_id",UUID.class),rs.getString("product_name"),rs.getObject("warehouse_id",UUID.class),
                    rs.getString("warehouse_name"),total,average,onHand,suggested,from,to,coverageDays,
                    "ISSUE_OUT stock movements (proxy for fulfilled demand; sales integration pending)");
            }, java.sql.Date.valueOf(from), java.sql.Date.valueOf(to), warehouseId, warehouseId);
    }
}
