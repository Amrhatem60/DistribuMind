package com.distribumind.modules.delivery.infrastructure.persistence;

import static com.distribumind.modules.delivery.presentation.dto.DeliveryPlanDtos.*;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DeliveryPlanRepository {
    private final JdbcTemplate jdbc;

    public DeliveryPlanRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void lockPlanning() {
        jdbc.execute("LOCK TABLE delivery_plans IN SHARE ROW EXCLUSIVE MODE");
    }

    public Optional<Plan> find(UUID id) {
        return jdbc.query("""
                SELECT p.*, v.registration_number, v.capacity, v.capacity_unit
                FROM delivery_plans p LEFT JOIN vehicles v ON p.vehicle_id = v.id WHERE p.id = ?
                """, (rs, row) -> new Plan(id, rs.getString("plan_number"), rs.getObject("planned_date", LocalDate.class),
                rs.getObject("vehicle_id", UUID.class), rs.getString("registration_number"),
                rs.getObject("driver_user_id", UUID.class), null, rs.getString("status"), rs.getBigDecimal("capacity"),
                rs.getString("capacity_unit"), instant(rs.getTimestamp("dispatched_at")),
                instant(rs.getTimestamp("completed_at")), stops(id), rs.getBigDecimal("delivery_cost")), id).stream().findFirst();
    }

    public List<UUID> planIds() {
        return jdbc.query("SELECT id FROM delivery_plans ORDER BY planned_date DESC, created_at DESC, id",
                (rs, row) -> rs.getObject("id", UUID.class));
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

    public void addStop(UUID id, UUID order, int sequence, String address, BigDecimal load) {
        jdbc.update("""
                INSERT INTO delivery_stops(plan_id, sales_order_id, stop_sequence, address_snapshot, load_weight_kg)
                VALUES (?, ?, ?, ?, ?)
                """, id, order, sequence, address, load);
    }

    public boolean lockActiveVehicle(UUID id) {
        return !jdbc.query("SELECT id FROM vehicles WHERE id = ? AND is_active FOR UPDATE",
                (rs, row) -> rs.getObject("id", UUID.class), id).isEmpty();
    }

    public void updateLoad(UUID stop, BigDecimal load) {
        jdbc.update("UPDATE delivery_stops SET load_weight_kg = ? WHERE id = ?", load, stop);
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

    private List<Stop> stops(UUID plan) {
        return jdbc.query("SELECT * FROM delivery_stops WHERE plan_id = ? ORDER BY stop_sequence",
                (rs, row) -> new Stop(rs.getObject("id", UUID.class), rs.getObject("sales_order_id", UUID.class),
                        rs.getInt("stop_sequence"), rs.getString("address_snapshot"), rs.getString("status"),
                        rs.getBigDecimal("load_weight_kg"), instant(rs.getTimestamp("delivered_at")),
                        instant(rs.getTimestamp("failed_at")), rs.getString("proof_reference")), plan);
    }

    private Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }
}
