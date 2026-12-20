package com.distribumind.shared.approval;

import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.distribumind.shared.exception.ConflictException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class IndependentApproval {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final WarehouseAccess access;

    public IndependentApproval(JdbcTemplate jdbc, ObjectMapper json, WarehouseAccess access) {
        this.jdbc = jdbc;
        this.json = json;
        this.access = access;
    }

    public void request(String operation, UUID record, String role, UUID assignment, Object material) {
        String actualRole = reviewRole(operation, role);
        jdbc.update("""
                INSERT INTO operation_reviews(operation,record_id,requester,requester_role,assignment_id,payload)
                VALUES (?,?,?,?,?,CAST(? AS jsonb))
                """, operation, record, access.actor(), actualRole, assignment, encode(material));
    }

    private String reviewRole(String operation, String role) {
        if (java.util.Set.of("PO_APPROVAL","RECEIVING_PLAN","SALES_AR_CORRECTION","SALES_CREDIT_EXCEPTION").contains(operation)) {
            return access.lockCommercialCapability(role);
        }
        if (access.hasRole("SUPER_ADMIN") && java.util.Set.of("STOCK_ADJUSTMENT","INVENTORY_OPENING","TRANSFER_RELEASE","RETURN_CREDIT").contains(operation)
                && java.util.Set.of("WAREHOUSE","FINANCE").contains(role)) {
            access.lockActiveRole("SUPER_ADMIN");
            return "SUPER_ADMIN";
        }
        access.lockActiveRole(role);
        return role;
    }

    public UUID requester(String operation, UUID record) {
        return jdbc.queryForList("SELECT requester FROM operation_reviews WHERE operation=? AND record_id=?",
                UUID.class, operation, record).stream().findFirst()
                .orElseThrow(() -> new ConflictException("A current independent review request is required"));
    }

    // Lock account rows before warehouse rows. The approval update revalidates live grants and payload.
    public void lockParticipants(String operation, UUID record, UUID... otherRequesters) {
        var ids = new java.util.TreeSet<UUID>();
        ids.add(access.actor());
        ids.add(requester(operation, record));
        ids.addAll(java.util.List.of(otherRequesters));
        for (UUID id : ids) {
            jdbc.queryForList("SELECT id FROM users WHERE id=? FOR SHARE", UUID.class, id);
        }
    }

    public void approve(String operation, UUID record, String role, Object material) {
        reviewRole(operation, role);
        int changed = jdbc.update("""
                UPDATE operation_reviews rev SET approved_by=?, approved_at=clock_timestamp()
                WHERE operation=? AND record_id=? AND approved_by IS NULL AND requester<>?
                  AND payload=CAST(? AS jsonb) AND EXISTS (
                    SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
                    WHERE u.id=rev.requester AND u.is_active AND r.name=rev.requester_role FOR SHARE OF u)
                  AND (assignment_id IS NULL OR EXISTS (
                    SELECT 1 FROM warehouse_assignments a JOIN warehouses w ON w.id=a.warehouse_id
                    WHERE a.id=rev.assignment_id AND a.user_id=rev.requester AND a.ends_at IS NULL
                      AND w.active AND w.operational_active FOR SHARE OF a,w))
                """, access.actor(), operation, record, access.actor(), encode(material));
        if (changed != 1) {
            throw new ConflictException("An eligible independent approver and a current, matching request are required");
        }
    }

    public boolean canReview(String operation, UUID record) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM operation_reviews rev
                    JOIN users u ON u.id=rev.requester AND u.is_active
                    JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
                    WHERE rev.operation=? AND rev.record_id=? AND rev.approved_by IS NULL AND rev.requester<>?
                    AND r.name=rev.requester_role
                    AND (rev.assignment_id IS NULL OR EXISTS (
                        SELECT 1 FROM warehouse_assignments a JOIN warehouses w ON w.id=a.warehouse_id
                        WHERE a.id=rev.assignment_id AND a.user_id=rev.requester AND a.ends_at IS NULL
                        AND w.active AND w.operational_active)))
                """, Boolean.class, operation, record, access.actor()));
    }

    private String encode(Object material) {
        try {
            return json.writeValueAsString(material);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize approval material", e);
        }
    }
}
