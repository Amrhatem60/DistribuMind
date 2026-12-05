package com.distribumind.modules.planning.presentation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class ScenarioDtos {
    private ScenarioDtos() {}

    public record ScenarioRequest(
            @NotBlank String name,
            @NotBlank String scenarioType,
            String baselinePeriod,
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
            String aiSummary
    ) {}

    public record ScenarioExplainRequest(
            String responseLanguage
    ) {}
}
