package com.distribumind.modules.warehouses.application.service;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.shared.exception.ConflictException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class WarehouseOrganizationService {
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final WarehouseAccess access;

    public WarehouseOrganizationService(JdbcTemplate jdbc, AuditService audit, WarehouseAccess access) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public List<Assignment> history(UUID warehouse) {
        if (jdbc.queryForList("SELECT id FROM warehouses WHERE id = ?", UUID.class, warehouse).isEmpty()) {
            throw WarehouseAccess.missing();
        }
        return jdbc.query("""
                SELECT * FROM warehouse_assignments WHERE warehouse_id = ? ORDER BY starts_at DESC, id
                """, (rs, row) -> new Assignment(
                rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), rs.getString("kind"),
                rs.getObject("starts_at", OffsetDateTime.class), rs.getObject("assigned_by", UUID.class),
                rs.getString("assignment_reason"), rs.getObject("ends_at", OffsetDateTime.class),
                rs.getObject("ended_by", UUID.class), rs.getString("end_reason")), warehouse);
    }

    public List<Assignment> assignMember(UUID warehouse, UUID user, String reason) {
        requireEligible(user, List.of("WAREHOUSE", "PURCHASING", "DELIVERY_COORDINATOR"));
        lockWarehouse(warehouse);
        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM warehouse_assignments
                    WHERE warehouse_id = ? AND user_id = ? AND kind = 'MEMBER' AND ends_at IS NULL)
                """, Boolean.class, warehouse, user))) {
            throw new ConflictException("User already has a current membership");
        }
        assign(warehouse, user, "MEMBER", reason);
        return history(warehouse);
    }

    public List<Assignment> assignPrimary(UUID warehouse, UUID user, UUID expectedAssignment, String reason) {
        requireEligible(user, List.of("WAREHOUSE"));
        lockWarehouse(warehouse);
        List<UUID> current = jdbc.queryForList("""
                SELECT id FROM warehouse_assignments
                WHERE warehouse_id = ? AND kind = 'PRIMARY_MANAGER' AND ends_at IS NULL
                """, UUID.class, warehouse);
        if (!java.util.Objects.equals(current.stream().findFirst().orElse(null), expectedAssignment)) {
            throw new ConflictException("The primary assignment changed. Refresh before trying again.");
        }
        if (expectedAssignment != null) {
            end(warehouse, expectedAssignment, reason);
        }
        assign(warehouse, user, "PRIMARY_MANAGER", reason);
        return history(warehouse);
    }

    public List<Assignment> revoke(UUID warehouse, UUID assignment, String reason) {
        boolean operational = lockWarehouse(warehouse);
        String kind = jdbc.queryForList("""
                SELECT kind FROM warehouse_assignments
                WHERE warehouse_id = ? AND id = ? AND ends_at IS NULL
                """, String.class, warehouse, assignment).stream().findFirst()
                .orElseThrow(WarehouseAccess::missing);
        if (operational && kind.equals("PRIMARY_MANAGER")) {
            throw new ConflictException("Assign a replacement primary manager or suspend warehouse operations first");
        }
        end(warehouse, assignment, reason);
        return history(warehouse);
    }

    public void setOperational(UUID warehouse, boolean operational, String reason) {
        lockWarehouse(warehouse);
        if (operational && !Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT w.active AND EXISTS (SELECT 1 FROM current_warehouse_assignments
                    WHERE warehouse_id = w.id AND kind = 'PRIMARY_MANAGER')
                FROM warehouses w WHERE w.id = ?
                """, Boolean.class, warehouse))) {
            throw new ConflictException("Activate the warehouse record and assign an eligible primary manager first");
        }
        jdbc.update("UPDATE warehouses SET operational_active = ?, updated_at = clock_timestamp() WHERE id = ?",
                operational, warehouse);
        audit.record(access.actor(), operational ? "WAREHOUSE_ACTIVATED" : "WAREHOUSE_SUSPENDED",
                "WAREHOUSE", warehouse.toString(), reason.strip());
    }

    private void requireEligible(UUID user, List<String> roles) {
        var active = jdbc.queryForList("SELECT is_active FROM users WHERE id = ? FOR UPDATE",
                Boolean.class, user);
        var accountRoles = jdbc.queryForList("""
                SELECT r.name FROM roles r JOIN user_roles ur ON ur.role_id = r.id WHERE ur.user_id = ?
                """, String.class, user);
        if (active.isEmpty() || !active.get(0) || accountRoles.stream().noneMatch(roles::contains)) {
            throw new ConflictException("Select an active account with an eligible functional role");
        }
    }

    private boolean lockWarehouse(UUID warehouse) {
        return jdbc.queryForList("SELECT operational_active FROM warehouses WHERE id = ? FOR UPDATE",
                Boolean.class, warehouse).stream().findFirst().orElseThrow(WarehouseAccess::missing);
    }

    private void assign(UUID warehouse, UUID user, String kind, String reason) {
        jdbc.update("""
                INSERT INTO warehouse_assignments(warehouse_id, user_id, kind, assigned_by, assignment_reason)
                VALUES (?, ?, ?, ?, ?)
                """, warehouse, user, kind, access.actor(), reason.strip());
        audit.record(access.actor(), "WAREHOUSE_ASSIGNMENT_CREATED", "WAREHOUSE", warehouse.toString(),
                kind + " assigned to " + user);
    }

    private void end(UUID warehouse, UUID assignment, String reason) {
        jdbc.update("""
                UPDATE warehouse_assignments SET ends_at = clock_timestamp(), ended_by = ?, end_reason = ?
                WHERE warehouse_id = ? AND id = ? AND ends_at IS NULL
                """, access.actor(), reason.strip(), warehouse, assignment);
        audit.record(access.actor(), "WAREHOUSE_ASSIGNMENT_ENDED", "WAREHOUSE", warehouse.toString(),
                "Ended assignment " + assignment);
    }

    public record Assignment(UUID id, UUID userId, String kind, OffsetDateTime startsAt, UUID assignedBy,
                             String assignmentReason, OffsetDateTime endsAt, UUID endedBy, String endReason) {}
}
