package com.distribumind.modules.planning.infrastructure.persistence.repository;

import com.distribumind.modules.planning.presentation.dto.ScenarioDtos.Metric;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ScenarioResultRepository {
    private final JdbcTemplate jdbc;

    public ScenarioResultRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Metric> list(UUID scenario) {
        return jdbc.query("""
                SELECT metric_name, unit, baseline_value, scenario_value, absolute_delta, percentage_delta
                FROM scenario_results WHERE scenario_id = ? ORDER BY metric_name, id
                """, (rs, row) -> new Metric(rs.getString("metric_name"), rs.getBigDecimal("baseline_value"),
                rs.getBigDecimal("scenario_value"), rs.getBigDecimal("absolute_delta"),
                rs.getBigDecimal("percentage_delta"), rs.getString("unit")), scenario);
    }

    public void replace(UUID scenario, List<Metric> metrics) {
        jdbc.update("DELETE FROM scenario_results WHERE scenario_id = ?", scenario);
        jdbc.batchUpdate("""
                INSERT INTO scenario_results(scenario_id, metric_name, unit, baseline_value, scenario_value,
                    absolute_delta, percentage_delta) VALUES (?, ?, ?, ?, ?, ?, ?)
                """, metrics.stream().map(metric -> new Object[]{scenario, metric.name(), metric.unit(),
                metric.baselineValue(), metric.proposedValue(), metric.absoluteDelta(), metric.percentageDelta()}).toList());
    }
}
