package com.distribumind.modules.auth.infrastructure.persistence.repository;

import com.distribumind.modules.auth.api.DeliveryDrivers;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DeliveryDriverDirectory implements DeliveryDrivers {
    private final JdbcTemplate jdbc;

    public DeliveryDriverDirectory(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public List<DriverIdentity> activeDrivers() {
        return jdbc.query("""
                SELECT DISTINCT u.id, u.full_name FROM users u JOIN user_roles ur ON ur.user_id = u.id
                JOIN roles r ON ur.role_id = r.id WHERE u.is_active AND r.name IN ('DELIVERY','SUPER_ADMIN') ORDER BY u.full_name, u.id
                """, (rs, row) -> new DriverIdentity(rs.getObject("id", UUID.class), rs.getString("full_name")));
    }
}
