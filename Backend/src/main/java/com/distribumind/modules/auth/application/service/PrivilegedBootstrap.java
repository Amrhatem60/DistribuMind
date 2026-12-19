package com.distribumind.modules.auth.application.service;

import com.distribumind.modules.auth.domain.model.User;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RoleRepository;
import com.distribumind.modules.auth.infrastructure.persistence.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Component
public class PrivilegedBootstrap implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final AccountAuthority authority;
    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder passwords;
    private final String email;
    private final String secret;

    public PrivilegedBootstrap(JdbcTemplate jdbc, AccountAuthority authority, UserRepository users,
                               RoleRepository roles, PasswordEncoder passwords,
                               @Value("${phase-e.bootstrap-email:}") String email,
                               @Value("${phase-e.bootstrap-secret:}") String secret) {
        this.jdbc = jdbc;
        this.authority = authority;
        this.users = users;
        this.roles = roles;
        this.passwords = passwords;
        this.email = email;
        this.secret = secret;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        if (email.isBlank() && secret.isBlank()) return;
        String identity = OtpIdentity.normalize(email);
        if (!identity.contains("@") || secret.length() < 24 || secret.length() > 64
                || !secret.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalStateException("Bootstrap requires a valid email and a random URL-safe secret of 24 to 64 characters");
        }
        authority.lockChanges();
        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                WHERE r.name = 'SUPER_ADMIN')
                """, Boolean.class))) return;
        if (users.existsByEmailIgnoreCase(identity)) {
            throw new IllegalStateException("Bootstrap requires a new account identifier");
        }
        User user = new User("System administrator", identity, passwords.encode(secret));
        user.setRoles(Set.of(roles.findByName("SUPER_ADMIN").orElseThrow()));
        users.save(user);
    }
}
