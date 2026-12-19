package com.distribumind.modules.auth.application.service;

import java.util.Collection;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.distribumind.modules.auth.domain.model.Role;
import com.distribumind.modules.auth.domain.model.User;
import com.distribumind.modules.auth.infrastructure.persistence.repository.UserRepository;

@Component
public class AccountAuthority {
    private final JdbcTemplate jdbc;
    private final UserRepository users;

    public AccountAuthority(JdbcTemplate jdbc, UserRepository users) {
        this.jdbc = jdbc;
        this.users = users;
    }

    public void lockChanges() {
        jdbc.queryForList("SELECT pg_advisory_xact_lock(8464401)");
    }

    void check(User target, Collection<Role> requested) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        User actor = authentication == null ? null : users.findByEmailIgnoreCase(authentication.getName()).orElse(null);
        if (actor == null || !actor.isActive()) throw new AccessDeniedException("Administrator required");
        boolean superAdmin = has(actor.getRoles(), "SUPER_ADMIN");
        if (!superAdmin && !has(actor.getRoles(), "ADMIN")) throw new AccessDeniedException("Administrator required");
        if (target != null && actor.getId().equals(target.getId())) {
            throw new AccessDeniedException("Another administrator must manage your account");
        }
        if (!superAdmin && (privileged(requested) || target != null && privileged(target.getRoles()))) {
            throw new AccessDeniedException("Super Admin authority is required");
        }
    }

    boolean hasOtherActiveSuperAdmin(User target) {
        var count = jdbc.queryForObject("""
                SELECT count(*) FROM users u JOIN user_roles ur ON ur.user_id = u.id
                JOIN roles r ON r.id = ur.role_id WHERE u.is_active AND r.name = 'SUPER_ADMIN' AND u.id <> ?
                """, Long.class, target.getId());
        return count != null && count > 0;
    }

    static boolean has(Collection<Role> roles, String name) {
        return roles.stream().anyMatch(role -> role.getName().equals(name));
    }

    private static boolean privileged(Collection<Role> roles) {
        return has(roles, "ADMIN") || has(roles, "SUPER_ADMIN");
    }
}
