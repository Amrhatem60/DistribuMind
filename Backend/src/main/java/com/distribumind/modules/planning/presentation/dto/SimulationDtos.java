package com.distribumind.modules.planning.presentation.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class SimulationDtos {
    private SimulationDtos() {}

    public enum Mode { SALES, INVENTORY, FINANCE }
    public enum Source { MANUAL, RECORDED_SALES, FORECAST }
    public enum Direction { MAXIMIZE, MINIMIZE }

    public record Origin(Source source, UUID productId, UUID warehouseId, LocalDate from, LocalDate to,
                         ForecastDtos.Frequency frequency, Integer horizon) {}
    public record Assumptions(String name, Map<String, BigDecimal> values) {}
    public record Objective(String metric, Direction direction) {}
    public record Axis(String field, List<BigDecimal> values) {}
    public record Sensitivity(int alternative, Axis x, Axis y) {}
    public record Request(Mode mode, Origin origin, Map<String, BigDecimal> baseline,
                          List<Assumptions> alternatives, Objective objective, Sensitivity sensitivity) {}
    public record SaveRequest(String name, Request request) {}
    public record Alternative(String name, List<ScenarioDtos.Metric> metrics) {}
    public record Rank(String name, BigDecimal value, String outcome) {}
    public record Cell(BigDecimal x, BigDecimal y, BigDecimal value) {}
    public record Grid(String x, String y, List<Cell> cells) {}
    public record Result(Mode mode, Origin origin, String unit, Map<String, Object> evidence,
                         List<Alternative> alternatives, Objective objective, List<Rank> ranking, Grid sensitivity,
                         List<String> formulas, List<String> warnings) {}
}
