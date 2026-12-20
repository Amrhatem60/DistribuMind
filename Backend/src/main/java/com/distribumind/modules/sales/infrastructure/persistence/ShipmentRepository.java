package com.distribumind.modules.sales.infrastructure.persistence;

import static com.distribumind.modules.sales.presentation.dto.ShipmentDtos.*;

import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ShipmentRepository {
    private static final String SHIPMENTS = """
            SELECT shipment.*, sale.order_number,sale.customer_id,sale.warehouse_id
            FROM sales_shipments shipment JOIN sales_orders sale ON sale.id=shipment.sales_order_id
            """;
    private final JdbcTemplate jdbc;

    public ShipmentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Shipment> find(UUID id) {
        return jdbc.query(SHIPMENTS + " WHERE shipment.id=?", this::shipment, id).stream().findFirst();
    }

    public List<Shipment> orderShipments(UUID order) {
        return jdbc.query(SHIPMENTS + " WHERE sale.id=? ORDER BY shipment.picked_at,shipment.id", this::shipment, order);
    }

    public List<Shipment> ready(UUID actor) {
        return jdbc.query(SHIPMENTS + """
                WHERE shipment.status='PACKED' AND (EXISTS (SELECT 1 FROM current_warehouse_assignments a WHERE a.warehouse_id=sale.warehouse_id AND a.user_id=?) OR EXISTS (SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id WHERE u.id=? AND u.is_active AND r.name='SUPER_ADMIN'))
                  AND NOT EXISTS (
                    SELECT 1 FROM delivery_stops stop JOIN delivery_plans plan ON plan.id=stop.plan_id
                    WHERE stop.sales_shipment_id=shipment.id AND plan.status <> 'CANCELLED')
                ORDER BY shipment.picked_at,shipment.id
                """, this::shipment, actor, actor);
    }

    private Shipment shipment(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        UUID id = rs.getObject("id", UUID.class);
        return new Shipment(id, rs.getObject("sales_order_id", UUID.class), rs.getString("order_number"),
                rs.getObject("customer_id", UUID.class), rs.getObject("warehouse_id", UUID.class),
                rs.getString("status"), rs.getString("shortage_reason"),
                jdbc.query("""
                        SELECT item.sales_order_item_id, sale.product_id,item.quantity
                        FROM sales_shipment_items item JOIN sales_order_items sale ON sale.id=item.sales_order_item_id
                        WHERE item.shipment_id=? ORDER BY item.sales_order_item_id
                        """, (line, index) -> new Line(line.getObject(1, UUID.class), line.getObject(2, UUID.class),
                        line.getBigDecimal(3)), id));
    }

    public Long requestedVersion(UUID id) {
        return jdbc.queryForObject("SELECT requested_version FROM sales_shipments WHERE id=?", Long.class, id);
    }

    public BigDecimal staged(UUID item) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(line.quantity),0) FROM sales_shipment_items line
                JOIN sales_shipments shipment ON shipment.id=line.shipment_id
                WHERE line.sales_order_item_id=? AND shipment.status IN ('PICKED','PACKED')
                """, BigDecimal.class, item);
    }

    public void create(UUID id, UUID order, UUID actor, String reason, Long expectedVersion, List<Line> lines) {
        try {
            jdbc.update("""
                    INSERT INTO sales_shipments(id,sales_order_id,status,picked_by,shortage_reason,requested_version)
                    VALUES (?,?,'PICKED',?,?,?)
                    """, id, order, actor, reason, expectedVersion);
        } catch (DuplicateKeyException duplicate) {
            throw new ConflictException("This shipment key has already been used");
        }
        for (Line line : lines) {
            jdbc.update("INSERT INTO sales_shipment_items(shipment_id,sales_order_item_id,quantity) VALUES (?,?,?)",
                    id, line.orderItemId(), line.quantity());
        }
    }

    public void pack(UUID id, UUID assignment) {
        jdbc.update("""
                UPDATE sales_shipments SET status='PACKED',pack_assignment_id=?,packed_at=clock_timestamp() WHERE id=?
                """, assignment, id);
    }

    public void transition(UUID id, String status, UUID deliveredBy) {
        jdbc.update("UPDATE sales_shipments SET status=?,delivered_by=? WHERE id=?", status, deliveredBy, id);
    }

    public boolean currentPackAuthorization(UUID id) {
        return !jdbc.queryForList("""
                SELECT a.id FROM sales_shipments shipment
                JOIN sales_orders sale ON sale.id=shipment.sales_order_id
                JOIN warehouse_assignments a ON a.id=shipment.pack_assignment_id AND a.warehouse_id=sale.warehouse_id
                JOIN users u ON u.id=a.user_id
                WHERE shipment.id=? AND a.ends_at IS NULL AND u.is_active AND EXISTS (
                    SELECT 1 FROM user_roles assigned JOIN roles role ON role.id=assigned.role_id
                    WHERE assigned.user_id=u.id AND ((a.kind IN ('MEMBER','PRIMARY_MANAGER') AND role.name='WAREHOUSE') OR (a.kind='SUPER_ADMIN_ACCESS' AND role.name='SUPER_ADMIN')))
                FOR SHARE OF a,u
                """, UUID.class, id).isEmpty();
    }

    public boolean assignedOutcomeActor(UUID shipment, UUID actor) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM delivery_stops stop JOIN delivery_plans plan ON plan.id=stop.plan_id
                    WHERE stop.sales_shipment_id=? AND stop.fulfilment_id=? AND plan.driver_user_id=?
                      AND plan.status='DISPATCHED')
                """, Boolean.class, shipment, shipment, actor));
    }

    public boolean attached(UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM delivery_stops stop JOIN delivery_plans plan ON plan.id=stop.plan_id
                              WHERE stop.sales_shipment_id=? AND plan.status<>'CANCELLED')
                """, Boolean.class, id));
    }

    public boolean dispatchLoadVerified(UUID id, UUID stop) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM delivery_stops target JOIN delivery_plans plan ON plan.id=target.plan_id
                    WHERE target.id=? AND target.sales_shipment_id=? AND target.fulfilment_id IS NULL
                    AND target.load_weight_kg>0 AND target.load_volume_m3>0 AND plan.status='ASSIGNED')
                """, Boolean.class, stop, id));
    }

    public void closeRemainder(UUID order, UUID actor, BigDecimal cancelled, String reason) {
        jdbc.update("INSERT INTO sales_remainder_closures(sales_order_id,closed_by,cancelled_net,reason) VALUES (?,?,?,?)",
                order, actor, cancelled, reason);
    }
}
