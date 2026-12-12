package com.distribumind.modules.sales.infrastructure.persistence;

import static com.distribumind.modules.sales.presentation.dto.FulfilmentDtos.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class FulfilmentRepository {
    private final JdbcTemplate jdbc;

    public FulfilmentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void create(UUID id, String number, UUID orderId, UUID warehouseId, UUID actor,
                       long sourceVersion, Long requestedVersion) {
        jdbc.update("""
                INSERT INTO fulfilments (id, fulfilment_number, sales_order_id, warehouse_id, status, fulfilled_at,
                    fulfilled_by,source_version,requested_version)
                VALUES (?, ?, ?, ?, 'POSTED', now(), ?, ?, ?)
                """, id, number, orderId, warehouseId, actor, sourceVersion, requestedVersion);
    }

    public Long requestedVersion(UUID id) {
        return jdbc.queryForObject("SELECT requested_version FROM fulfilments WHERE id=?", Long.class, id);
    }

    public void addLine(UUID fulfilment, UUID orderItem, UUID product, BigDecimal quantity, UUID operation,
                        BigDecimal fulfilledBefore) {
        jdbc.update("""
                INSERT INTO fulfilment_items (fulfilment_id, sales_order_item_id, product_id, quantity, unit_cost,
                    fulfilled_before,inventory_operation_id)
                SELECT ?,?,?,?, CASE WHEN round(unit_cost,4)<10000000000 THEN round(unit_cost,4) END, ?, id
                FROM inventory_operations WHERE id=?
                """, fulfilment, orderItem, product, quantity, fulfilledBefore, operation);
        jdbc.update("UPDATE sales_order_items SET fulfilled_qty = fulfilled_qty + ? WHERE id = ?", quantity, orderItem);
    }

    public Optional<Fulfilment> find(UUID id) {
        return jdbc.query("SELECT * FROM fulfilments WHERE id = ?", (rs, row) -> new Fulfilment(
                rs.getObject("id", UUID.class), rs.getString("fulfilment_number"),
                rs.getObject("sales_order_id", UUID.class), rs.getObject("warehouse_id", UUID.class),
                rs.getTimestamp("fulfilled_at") == null ? null : rs.getTimestamp("fulfilled_at").toInstant(),
                rs.getString("status"), items(id)), id).stream().findFirst();
    }

    public List<Fulfilment> forOrder(UUID orderId, boolean showCost) {
        return jdbc.query("""
                SELECT * FROM fulfilments WHERE sales_order_id = ? ORDER BY created_at DESC, id
                """, (rs, row) -> {
            UUID id = rs.getObject("id", UUID.class);
            var posted = rs.getTimestamp("fulfilled_at");
            Instant at = posted == null ? null : posted.toInstant();
            List<FulfilmentLine> items = items(id);
            if (!showCost) items = items.stream().map(item -> new FulfilmentLine(
                    item.id(), item.orderItemId(), item.productId(), item.quantity(), null)).toList();
            return new Fulfilment(id, rs.getString("fulfilment_number"), orderId,
                    rs.getObject("warehouse_id", UUID.class), at, rs.getString("status"), items);
        }, orderId);
    }

    private List<FulfilmentLine> items(UUID id) {
        return jdbc.query("""
                SELECT f.*,coalesce(o.unit_cost,f.unit_cost) AS captured_unit_cost
                FROM fulfilment_items f LEFT JOIN inventory_operations o ON o.id=f.inventory_operation_id
                WHERE f.fulfilment_id = ? ORDER BY f.product_id,f.id
                """, (rs, row) -> new FulfilmentLine(rs.getObject("id", UUID.class),
                rs.getObject("sales_order_item_id", UUID.class), rs.getObject("product_id", UUID.class),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("captured_unit_cost")), id);
    }
}
