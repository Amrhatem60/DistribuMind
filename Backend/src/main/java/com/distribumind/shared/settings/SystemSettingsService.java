package com.distribumind.shared.settings;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;

@Service
public class SystemSettingsService {
    private final JdbcTemplate jdbc;

    public SystemSettingsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public boolean reservationEnabled() {
        String value = jdbc.queryForObject(
                "SELECT value FROM system_settings WHERE key = ?",
                String.class,
                "reservation_enabled"
        );
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalStateException("Invalid reservation_enabled setting");
    }

    @Transactional(readOnly = true)
    public BigDecimal maxDiscountPercentage() {
        BigDecimal limit = jdbc.queryForObject(
                "SELECT value::numeric FROM system_settings WHERE key = 'max_discount_pct'", BigDecimal.class);
        if (limit == null || limit.signum() < 0 || limit.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalStateException("Invalid max_discount_pct setting");
        }
        return limit;
    }

    @Transactional(readOnly = true)
    public boolean vehicleOverloadOverrideEnabled() {
        return Boolean.parseBoolean(jdbc.queryForObject(
                "SELECT value FROM system_settings WHERE key = 'allow_vehicle_overload_override'", String.class));
    }
}
