package com.distribumind.modules.planning.presentation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.List;
import java.util.UUID;

public final class ScenarioDtos {
    private ScenarioDtos() {}

    public record ScenarioRequest(
            @NotBlank @Size(max = 180) String name,
            @NotBlank @Size(max = 100) String scenarioType,
            @NotBlank @Size(max = 100) String baselinePeriod,
            @NotEmpty Map<String, Object> inputs
    ) {}

    public record ScenarioResponse(
            UUID id,
            String name,
            String scenarioType,
            String baselinePeriod,
            Instant snapshotAt,
            Map<String, Object> inputs,
            String status,
            String aiSummary,
            String aiSummarySource,
            String formulaVersion,
            Map<String, Object> baselineSnapshot,
            List<String> assumptions,
            List<String> limitations,
            List<Metric> metrics
    ) {}

    public record ScenarioExplainRequest(
            String responseLanguage
    ) {}

    public record Metric(String name, BigDecimal baselineValue, BigDecimal proposedValue, BigDecimal absoluteDelta,
                         BigDecimal percentageDelta, String unit) {}

    public record ScenarioSummary(UUID id, String name, String scenarioType, String status, Instant snapshotAt) {}
}
