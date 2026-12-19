package com.distribumind.modules.delivery.infrastructure.persistence;

import static com.distribumind.modules.delivery.presentation.dto.DeliveryPlanDtos.*;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DeliveryPlanRepository {
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public DeliveryPlanRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    public void lockPlanning() {
        jdbc.execute("LOCK TABLE delivery_plans IN SHARE ROW EXCLUSIVE MODE");
    }

    private static final String PLAN_SCOPE = """
            (? OR (? AND p.driver_user_id=?) OR (?
              AND EXISTS (SELECT 1 FROM delivery_stops s WHERE s.plan_id=p.id)
              AND NOT EXISTS (SELECT 1 FROM delivery_stops s JOIN sales_orders o ON o.id=s.sales_order_id
                WHERE s.plan_id=p.id AND NOT EXISTS (SELECT 1 FROM current_warehouse_assignments a
                    WHERE a.user_id=? AND a.warehouse_id=o.warehouse_id))))
            """;

    public Optional<Plan> find(UUID id, UUID actor, boolean enterprise, boolean driver, boolean siteRead) {
        return jdbc.query(PLAN_SELECT + " WHERE p.id=? AND " + PLAN_SCOPE,
                (rs,row)->mapPlan(rs),id,enterprise,driver,actor,siteRead,actor).stream().findFirst()
                .map(plan -> withStops(plan, stopsByPlan(List.of(id)).getOrDefault(id, List.of())));
    }

    private static final String PLAN_SELECT = """
            SELECT p.*, v.registration_number, v.capacity, v.capacity_unit
            FROM delivery_plans p LEFT JOIN vehicles v ON p.vehicle_id = v.id
            """;

    public record DashboardCounts(long plans, long delivered, long failed, long pending) {}

    public DashboardCounts dashboardCounts(UUID actor, boolean enterprise, boolean siteRead, UUID site,
                                           LocalDate from, LocalDate to) {
        return jdbc.queryForObject("""
                SELECT count(DISTINCT p.id) FILTER (WHERE p.planned_date BETWEEN ? AND ?) AS plans,
                       count(*) FILTER (WHERE p.planned_date BETWEEN ? AND ? AND s.status='DELIVERED'
                           AND s.delivered_at IS NOT NULL) AS delivered,
                       count(*) FILTER (WHERE p.planned_date BETWEEN ? AND ? AND s.status='FAILED') AS failed,
                       count(*) FILTER (WHERE p.status IN ('PLANNED','ASSIGNED','DISPATCHED')
                           AND s.status='PENDING') AS pending
                FROM delivery_plans p LEFT JOIN delivery_stops s ON s.plan_id=p.id
                LEFT JOIN sales_orders o ON o.id=s.sales_order_id
                WHERE p.status IN ('PLANNED','ASSIGNED','DISPATCHED','COMPLETED')
                  AND (CAST(? AS uuid) IS NULL OR o.warehouse_id=?) AND
                """ + PLAN_SCOPE,
                (row, index) -> new DashboardCounts(row.getLong("plans"),row.getLong("delivered"),
                        row.getLong("failed"),row.getLong("pending")), from,to,from,to,from,to,site,site,
                enterprise,false,actor,siteRead,actor);
    }

    private Plan mapPlan(ResultSet rs) throws SQLException {
        return new Plan(rs.getObject("id", UUID.class), rs.getString("plan_number"), rs.getObject("planned_date", LocalDate.class),
                rs.getObject("vehicle_id", UUID.class), rs.getString("registration_number"),
                rs.getObject("driver_user_id", UUID.class), null, rs.getString("status"), rs.getBigDecimal("capacity"),
                rs.getString("capacity_unit"), instant(rs.getTimestamp("dispatched_at")),
                instant(rs.getTimestamp("completed_at")), List.of(), rs.getBigDecimal("delivery_cost"));
    }

    public List<Plan> list(UUID actor, boolean enterprise,boolean driver,boolean siteRead,String status, long offset, int limit) {
        var page = jdbc.query(PLAN_SELECT + " WHERE " + PLAN_SCOPE + """

                  AND (CAST(? AS varchar) IS NULL OR p.status=?)
                ORDER BY p.planned_date DESC, p.created_at DESC, p.id OFFSET ? LIMIT ?
                """, (rs, row) -> mapPlan(rs), enterprise,driver,actor,siteRead,actor,status,status,offset,limit);
        if (page.isEmpty()) return page;
        var stops = stopsByPlan(page.stream().map(Plan::id).toList());
        return page.stream().map(plan -> withStops(plan, stops.getOrDefault(plan.id(), List.of()))).toList();
    }

    private Plan withStops(Plan plan, List<Stop> stops) {
        return new Plan(plan.id(), plan.number(), plan.plannedDate(), plan.vehicleId(), plan.registration(),
                plan.driverId(), plan.driverName(), plan.status(), plan.capacity(), plan.capacityUnit(),
                plan.dispatchedAt(), plan.completedAt(), stops, plan.deliveryCost());
    }

    public boolean vehicleAlreadyPlanned(UUID vehicleId, LocalDate date, UUID except) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM delivery_plans WHERE vehicle_id = ? AND planned_date = ?
                    AND status IN ('DRAFT', 'PLANNED', 'ASSIGNED', 'DISPATCHED') AND id <> ?)
                """, Boolean.class, vehicleId, date, except));
    }

    public boolean orderAlreadyPlanned(UUID orderId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM delivery_stops s JOIN delivery_plans p ON p.id = s.plan_id
                    WHERE s.sales_order_id = ? AND p.status IN ('DRAFT', 'PLANNED', 'ASSIGNED', 'DISPATCHED'))
                """, Boolean.class, orderId));
    }

    public void create(UUID id, String number, PlanRequest request) {
        jdbc.update("""
                INSERT INTO delivery_plans(id, plan_number, planned_date, vehicle_id, driver_user_id, status)
                VALUES (?, ?, ?, ?, ?, 'PLANNED')
                """, id, number, request.plannedDate(), request.vehicleId(), request.driverId());
    }

    public void addStop(UUID id, UUID order, UUID shipment, int sequence, String address) {
        jdbc.update("""
                INSERT INTO delivery_stops(plan_id, sales_order_id, sales_shipment_id, stop_sequence, address_snapshot)
                VALUES (?, ?, ?, ?, ?)
                """, id, order, shipment, sequence, address);
    }

    public void linkDispatch(UUID stop, UUID shipment) {
        if (jdbc.update("""
                UPDATE delivery_stops SET fulfilment_id=? WHERE id=? AND sales_shipment_id=? AND fulfilment_id IS NULL
                """, shipment, stop, shipment) != 1) {
            throw new com.distribumind.shared.exception.ConflictException("The stop already has stock issue evidence");
        }
    }

    public boolean lockActiveVehicle(UUID id) {
        return !jdbc.query("SELECT id FROM vehicles WHERE id = ? AND is_active FOR UPDATE",
                (rs, row) -> rs.getObject("id", UUID.class), id).isEmpty();
    }

    public BigDecimal vehicleVolumeCapacity(UUID vehicleId) {
        return jdbc.queryForObject("SELECT volume_capacity_m3 FROM vehicles WHERE id=?", BigDecimal.class, vehicleId);
    }

    public record LoadDimensions(String sku, BigDecimal weightKg, BigDecimal volumeM3, boolean verified) {}

    public Map<UUID, LoadDimensions> lockLoadDimensions(List<UUID> products) {
        return named.query("""
                SELECT id,sku,weight,volume,dispatch_dimensions_verified FROM products
                WHERE id IN (:ids) ORDER BY id FOR SHARE
                """, Map.of("ids", products), rs -> {
            var measurements = new HashMap<UUID, LoadDimensions>();
            while (rs.next()) {
                measurements.put(rs.getObject("id", UUID.class), new LoadDimensions(rs.getString("sku"),
                        rs.getBigDecimal("weight"), rs.getBigDecimal("volume"),
                        rs.getBoolean("dispatch_dimensions_verified")));
            }
            return measurements;
        });
    }

    public void updateLoad(UUID stop, BigDecimal weight, BigDecimal volume) {
        jdbc.update("UPDATE delivery_stops SET load_weight_kg=?,load_volume_m3=? WHERE id=?", weight, volume, stop);
    }

    public void transition(UUID id, String status) {
        jdbc.update("""
                UPDATE delivery_plans SET status = ?,
                  dispatched_at = CASE WHEN ? = 'DISPATCHED' THEN now() ELSE dispatched_at END,
                  completed_at = CASE WHEN ? = 'COMPLETED' THEN now() ELSE completed_at END
                WHERE id = ?
                """, status, status, status, id);
    }

    public void recordCost(UUID plan, BigDecimal cost) {
        jdbc.update("UPDATE delivery_plans SET delivery_cost = ? WHERE id = ?", cost, plan);
    }

    public boolean finishStop(UUID plan, UUID stop, StopUpdate request) {
        String result = request.result().name();
        return jdbc.update("""
                UPDATE delivery_stops SET status = ?, proof_reference = ?,
                    delivered_at = CASE WHEN ? = 'DELIVERED' THEN now() ELSE delivered_at END,
                    failed_at = CASE WHEN ? = 'FAILED' THEN now() ELSE failed_at END
                WHERE id = ? AND plan_id = ? AND status = 'PENDING'
                """, result, request.proofReference(), result, result, stop, plan) == 1;
    }

    private Map<UUID, List<Stop>> stopsByPlan(List<UUID> plans) {
        return named.query("SELECT * FROM delivery_stops WHERE plan_id IN (:plans) ORDER BY plan_id,stop_sequence",
                Map.of("plans", plans), rs -> {
            Map<UUID, List<Stop>> stops = new HashMap<>();
            while (rs.next()) {
                UUID plan = rs.getObject("plan_id", UUID.class);
                stops.computeIfAbsent(plan, key -> new ArrayList<>()).add(
                        new Stop(rs.getObject("id", UUID.class), rs.getObject("sales_order_id", UUID.class),
                        rs.getInt("stop_sequence"), rs.getString("address_snapshot"), rs.getString("status"),
                        rs.getBigDecimal("load_weight_kg"), instant(rs.getTimestamp("delivered_at")),
                        instant(rs.getTimestamp("failed_at")), rs.getString("proof_reference"),
                        rs.getObject("sales_shipment_id", UUID.class), rs.getObject("fulfilment_id", UUID.class)));
            }
            return stops;
        });
    }

    private Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }
}
