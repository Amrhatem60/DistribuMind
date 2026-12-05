package com.distribumind.modules.planning.application.service;

import com.distribumind.modules.planning.domain.model.Scenario;
import com.distribumind.modules.planning.infrastructure.persistence.repository.ScenarioRepository;
import com.distribumind.modules.planning.presentation.dto.ScenarioDtos.*;
import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.shared.integration.AiServiceClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class ScenarioService {
    private final ScenarioRepository scenarios;
    private final AiServiceClient aiService;

    public ScenarioService(ScenarioRepository scenarios, AiServiceClient aiService) {
        this.scenarios = scenarios;
        this.aiService = aiService;
    }

    public ScenarioResponse create(ScenarioRequest request) {
        Scenario scenario = scenarios.save(new Scenario(
                request.name().trim(),
                request.scenarioType().trim(),
                request.baselinePeriod() == null ? null : request.baselinePeriod().trim(),
                request.inputs(),
                null
        ));
        return response(scenario);
    }

    @Transactional(readOnly = true)
    public ScenarioResponse get(UUID id) {
        return response(find(id));
    }

    public ScenarioResponse run(UUID id) {
        Scenario scenario = find(id);
        scenario.setStatus("RUN");
        return response(scenario);
    }

    public ScenarioResponse explain(UUID id, ScenarioExplainRequest request) {
        Scenario scenario = find(id);
        Map<String, Object> businessData = new LinkedHashMap<>();
        businessData.put("scenario", Map.of(
                "name", scenario.getName(),
                "scenario_type", scenario.getScenarioType(),
                "baseline_period", scenario.getBaselinePeriod() == null
                        ? "" : scenario.getBaselinePeriod(),
                "snapshot_at", scenario.getSnapshotAt().toString()
        ));
        businessData.put("inputs", scenario.getInputs());
        aiService.explainScenario(
                businessData,
                request == null ? "en" : request.responseLanguage()
        ).ifPresent(scenario::setAiSummary);
        return response(scenario);
    }

    private Scenario find(UUID id) {
        return scenarios.findById(id)
                .orElseThrow(() -> new NotFoundException("Scenario not found"));
    }

    private ScenarioResponse response(Scenario scenario) {
        return new ScenarioResponse(
                scenario.getId(),
                scenario.getName(),
                scenario.getScenarioType(),
                scenario.getBaselinePeriod(),
                scenario.getSnapshotAt(),
                scenario.getInputs(),
                scenario.getStatus(),
                scenario.getAiSummary()
        );
    }
}
