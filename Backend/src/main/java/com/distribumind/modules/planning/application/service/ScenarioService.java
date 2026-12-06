package com.distribumind.modules.planning.application.service;

import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.planning.domain.model.Scenario;
import com.distribumind.modules.planning.infrastructure.persistence.repository.ScenarioRepository;
import com.distribumind.modules.planning.infrastructure.persistence.repository.ScenarioResultRepository;
import com.distribumind.modules.planning.presentation.dto.ScenarioDtos.*;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.shared.integration.AiServiceClient;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class ScenarioService {
    private final ScenarioRepository scenarios;
    private final CurrentUserFacade currentUser;
    private final ScenarioCalculator calculator;
    private final ScenarioResultRepository results;
    private final AiServiceClient ai;

    public ScenarioService(ScenarioRepository scenarios, CurrentUserFacade currentUser, ScenarioCalculator calculator,
                           ScenarioResultRepository results, AiServiceClient ai) {
        this.scenarios = scenarios;
        this.currentUser = currentUser;
        this.calculator = calculator;
        this.results = results;
        this.ai = ai;
    }

    public ScenarioResponse create(ScenarioRequest request) {
        String type = ScenarioCalculator.type(request.scenarioType()).name();
        ScenarioCalculator.period(request.baselinePeriod());
        Scenario scenario = scenarios.save(new Scenario(
                request.name().trim(),
                type,
                request.baselinePeriod(),
                request.inputs(),
                currentUser.currentUserId().orElseThrow()
        ));
        return response(scenario);
    }

    @Transactional(readOnly = true)
    public List<ScenarioSummary> list() {
        return scenarios.findAll(PageRequest.of(0, 100, Sort.by(Sort.Direction.DESC, "createdAt"))).stream()
                .map(scenario -> new ScenarioSummary(scenario.getId(), scenario.getName(), scenario.getScenarioType(),
                        scenario.getStatus(), scenario.getSnapshotAt())).toList();
    }

    @Transactional(readOnly = true)
    public ScenarioResponse get(UUID id) {
        return response(find(id));
    }

    public ScenarioResponse run(UUID id) {
        Scenario scenario = scenarios.lock(id).orElseThrow(() -> new NotFoundException("Scenario not found"));
        if (scenario.getFormulaVersion() != null) return response(scenario);
        var type = ScenarioCalculator.type(scenario.getScenarioType());
        if (scenario.getBaselinePeriod() == null) throw new ConflictException("Create a draft with an explicit baseline period");
        var period = ScenarioCalculator.period(scenario.getBaselinePeriod());
        var calculation = calculator.calculate(type, period, scenario.getInputs());
        results.replace(id, calculation.metrics());
        scenario.recordCalculation(ScenarioCalculator.VERSION, calculation.snapshot(),
                calculation.assumptions(), calculation.limitations());
        return response(scenario);
    }

    public ScenarioResponse explain(UUID id, ScenarioExplainRequest request) {
        Scenario scenario = find(id);
        List<Metric> metrics = results.list(id);
        if (scenario.getFormulaVersion() == null || metrics.isEmpty()) {
            throw new ConflictException("Calculate and save scenario results before requesting an explanation");
        }
        String type = scenario.getScenarioType();
        var payload = Map.of(
                "scenarioName", type.replace('_', ' ').toLowerCase(Locale.ROOT),
                "scenarioType", type,
                "snapshotAt", scenario.getSnapshotAt().toString(),
                "metrics", metrics,
                "assumptions", scenario.getAssumptions(),
                "limitations", scenario.getLimitations());
        ai.explainScenario(payload, request == null ? "en" : request.responseLanguage()).ifPresent(scenario::setAiSummary);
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
                scenario.getFormulaVersion() == null ? null : scenario.getAiSummary(),
                scenario.getFormulaVersion(),
                scenario.getBaselineSnapshot(),
                scenario.getAssumptions(),
                scenario.getLimitations(),
                scenario.getFormulaVersion() == null ? List.of() : results.list(scenario.getId())
        );
    }
}
