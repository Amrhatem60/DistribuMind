package com.distribumind.modules.warehouses.application.service;

import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class WarehouseAccess {
    private final JdbcTemplate jdbc;
    private final CurrentUserFacade currentUser;

    public WarehouseAccess(JdbcTemplate jdbc, CurrentUserFacade currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    public UUID actor() {
        return currentUser.currentUserId().orElseThrow(WarehouseAccess::missing);
    }

    public boolean hasRole(String role) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role));
    }

    public boolean oversight() {
        return hasRole("ADMIN") || financialOversight();
    }

    public boolean financialOversight() {
        return hasRole("MANAGER") || hasRole("FINANCE") || hasRole("SUPER_ADMIN");
    }

    public List<UUID> assignedSites() {
        return jdbc.queryForList("""
                SELECT DISTINCT warehouse_id FROM current_warehouse_assignments
                WHERE user_id = ? ORDER BY warehouse_id
                """, UUID.class, actor());
    }

    public UUID orderSite(UUID order) {
        return jdbc.queryForList("SELECT warehouse_id FROM sales_orders WHERE id=? AND warehouse_id IS NOT NULL",
                UUID.class,order).stream().findFirst().orElseThrow(WarehouseAccess::missing);
    }

    public void requireRead(UUID site) {
        if (!oversight() && !assignedSites().contains(site)) {
            throw missing();
        }
    }

    public void requireOperation(UUID site, String role) {
        if (hasRole("SUPER_ADMIN") && List.of("WAREHOUSE","DELIVERY_COORDINATOR","PURCHASING").contains(role)) {
            lockActiveRole("SUPER_ADMIN");
            requireReady(lockSite(site));
            if (!role.equals("PURCHASING")) privilegedEvidence(site);
            return;
        }
        lockActiveRole(role);
        boolean ready = lockSite(site);
        if (!assignedSites().contains(site)) {
            throw missing();
        }
        requireReady(ready);
    }

    public UUID assignmentId(UUID site, boolean primaryOnly) {
        if (hasRole("SUPER_ADMIN")) {
            lockActiveRole("SUPER_ADMIN");
            requireReady(lockSite(site));
            return privilegedEvidence(site);
        }
        return jdbc.queryForList("""
                SELECT id FROM warehouse_assignments WHERE warehouse_id=? AND user_id=? AND ends_at IS NULL
                AND (NOT ? OR kind='PRIMARY_MANAGER') ORDER BY kind DESC LIMIT 1
                """, UUID.class, site, actor(), primaryOnly).stream().findFirst().orElseThrow(WarehouseAccess::missing);
    }

    public boolean canOperate(UUID site, boolean primaryOnly) {
        if (hasRole("SUPER_ADMIN")) {
            return Boolean.TRUE.equals(jdbc.queryForObject(
                    "SELECT EXISTS(SELECT 1 FROM warehouses WHERE id=? AND active AND operational_active)", Boolean.class, site));
        }
        return hasRole("WAREHOUSE") && Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM current_warehouse_assignments a JOIN warehouses w ON w.id=a.warehouse_id
                    WHERE a.warehouse_id=? AND a.user_id=? AND w.active AND w.operational_active
                    AND (NOT ? OR a.kind='PRIMARY_MANAGER'))
                """, Boolean.class, site, actor(), primaryOnly));
    }

    public void requirePrimary(UUID site) {
        requireOperation(site, "WAREHOUSE");
        if (hasRole("SUPER_ADMIN")) return;
        if (!Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM current_warehouse_assignments
                               WHERE warehouse_id = ? AND user_id = ? AND kind = 'PRIMARY_MANAGER')
                """, Boolean.class, site, actor()))) {
            throw missing();
        }
    }

    private UUID privilegedEvidence(UUID site) {
        UUID user = actor();
        jdbc.update("""
                INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
                VALUES (?,?,'SUPER_ADMIN_ACCESS',?,'Company-wide Super Admin authority for warehouse operation')
                ON CONFLICT (warehouse_id,user_id,kind) WHERE ends_at IS NULL DO NOTHING
                """,site,user,user);
        return jdbc.queryForObject("""
                SELECT id FROM warehouse_assignments WHERE warehouse_id=? AND user_id=?
                  AND kind='SUPER_ADMIN_ACCESS' AND ends_at IS NULL
                """,UUID.class,site,user);
    }

    public void requireCommercialSite(UUID site) {
        requireReady(lockSite(site));
    }

    public String lockCommercialCapability(String requiredRole) {
        String actual = hasRole("SUPER_ADMIN") && List.of("MANAGER","FINANCE","PURCHASING").contains(requiredRole)
                ? "SUPER_ADMIN" : requiredRole;
        lockActiveRole(actual);
        return actual;
    }

    /** Used only for operations whose evidence records the actor directly, without requiring an assignment ID. */
    public void requireCompanyOperation(UUID site, String functionalRole) {
        if (hasRole("SUPER_ADMIN") && List.of("PURCHASING","WAREHOUSE").contains(functionalRole)) {
            lockActiveRole("SUPER_ADMIN");
            requireReady(lockSite(site));
        } else {
            requireOperation(site, functionalRole);
        }
    }

    public void lockActiveRole(String role) {
        if (!hasRole(role) || jdbc.queryForList("""
                SELECT u.id FROM users u
                WHERE u.id = ? AND u.is_active AND EXISTS (
                    SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                    WHERE ur.user_id = u.id AND r.name = ?
                ) FOR SHARE
                """, UUID.class, actor(), role).isEmpty()) {
            throw missing();
        }
    }

    private boolean lockSite(UUID site) {
        return jdbc.query("""
                SELECT active AND operational_active FROM warehouses WHERE id = ? FOR SHARE
                """, (record, row) -> record.getBoolean(1), site).stream().findFirst()
                .orElseThrow(WarehouseAccess::missing);
    }

    private void requireReady(boolean ready) {
        if (!ready) {
            throw new ConflictException("Warehouse operations are on hold until the warehouse is activated");
        }
    }

    public static NotFoundException missing() {
        return new NotFoundException("Record not found");
    }
}
