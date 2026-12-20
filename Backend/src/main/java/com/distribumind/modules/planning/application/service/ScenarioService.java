package com.distribumind.modules.planning.application.service;

import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.planning.domain.model.Scenario;
import com.distribumind.modules.planning.infrastructure.persistence.repository.ScenarioRepository;
import com.distribumind.modules.planning.infrastructure.persistence.repository.ScenarioResultRepository;
import com.distribumind.modules.planning.presentation.dto.ScenarioDtos.*;
import com.distribumind.modules.planning.presentation.dto.SimulationDtos;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.shared.integration.AiServiceClient;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
@Transactional
public class ScenarioService {
    public static final String SIMULATION = "BUSINESS_SIMULATION_V2";
    private final ScenarioRepository scenarios;
    private final CurrentUserFacade currentUser;
    private final ScenarioCalculator calculator;
    private final ScenarioResultRepository results;
    private final AiServiceClient ai;
    private final TransactionTemplate transactions;

    public ScenarioService(ScenarioRepository scenarios, CurrentUserFacade currentUser, ScenarioCalculator calculator,
                           ScenarioResultRepository results, AiServiceClient ai, PlatformTransactionManager manager) {
        this.scenarios = scenarios;
        this.currentUser = currentUser;
        this.calculator = calculator;
        this.results = results;
        this.ai = ai;
        this.transactions = new TransactionTemplate(manager);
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
        var page = PageRequest.of(0, 100, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        var visible = companyScenarioRead() ? scenarios.findAll(page).getContent()
                : scenarios.findByCreatedBy(owner(), page);
        return visible.stream()
                .map(scenario -> new ScenarioSummary(scenario.getId(), scenario.getName(), scenario.getScenarioType(),
                        scenario.getStatus(), scenario.getSnapshotAt())).toList();
    }

    @Transactional(readOnly = true)
    public ScenarioResponse get(UUID id) {
        return response(companyScenarioRead() ? scenarios.findById(id).orElseThrow(() -> new NotFoundException("Scenario not found")) : find(id));
    }

    @Transactional(readOnly = true)
    public Optional<ScenarioResponse> latestCalculatedForCurrentUser() {
        return currentUser.currentUserId()
                .flatMap(scenarios::findFirstByCreatedByAndFormulaVersionIsNotNullOrderBySnapshotAtDescIdAsc)
                .map(this::response);
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    @Transactional(readOnly = true)
    public List<ScenarioResponse> recentCalculatedForCurrentUser() {
        return scenarios.findByCreatedByAndFormulaVersionIsNotNullOrderBySnapshotAtDescIdAsc(owner(),PageRequest.of(0,3))
                .stream().map(this::response).toList();
    }

    public ScenarioResponse run(UUID id) {
        Scenario scenario = lock(id);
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

    @Transactional(propagation = Propagation.NEVER)
    public ScenarioResponse explain(UUID id, ScenarioExplainRequest request) {
        ScenarioResponse saved = transactions.execute(status -> response(find(id)));
        if (SIMULATION.equals(saved.scenarioType())) {
            throw new ConflictException("Open the saved comparison for its calculation explanations.");
        }
        if (saved.formulaVersion() == null || saved.metrics().isEmpty()) {
            throw new ConflictException("Calculate and save scenario results before requesting an explanation");
        }
        String type = saved.scenarioType();
        var payload = Map.of(
                "scenarioName", type.replace('_', ' ').toLowerCase(Locale.ROOT),
                "scenarioType", type,
                "snapshotAt", saved.snapshotAt().toString(),
                "metrics", saved.metrics(),
                "assumptions", saved.assumptions(),
                "limitations", saved.limitations());
        var reply = ai.scenarioResult(payload, request == null ? "en" : request.responseLanguage())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Scenario explanation is temporarily unavailable."));
        return transactions.execute(status -> {
            Scenario scenario = lock(id);
            scenario.setAiSummary(reply.explanation(), reply.source());
            return response(scenario);
        });
    }

    private boolean companyScenarioRead() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_SUPER_ADMIN"));
    }

    private Scenario find(UUID id) {
        return scenarios.findByIdAndCreatedBy(id, owner())
                .orElseThrow(() -> new NotFoundException("Scenario not found"));
    }

    private UUID owner() {
        return currentUser.currentUserId().orElseThrow(() -> new NotFoundException("Scenario not found"));
    }

    private Scenario lock(UUID id) {
        return scenarios.lock(id, owner()).orElseThrow(() -> new NotFoundException("Scenario not found"));
    }

    public ScenarioResponse saveSimulation(String name, SimulationDtos.Request request, SimulationDtos.Result result,
                                           ObjectMapper json) {
        var origin = request.origin();
        String period = origin.from() != null && origin.to() != null ? origin.from() + "/" + origin.to() : null;
        var scenario = scenarios.save(new Scenario(name, SIMULATION, period,
                json.convertValue(request, new TypeReference<Map<String, Object>>() {}), owner()));
        scenario.recordCalculation("2.0.0", json.convertValue(result, new TypeReference<Map<String, Object>>() {}),
                result.formulas(), result.warnings());
        return response(scenario);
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
                scenario.getFormulaVersion() == null ? null : scenario.getAiSummarySource(),
                scenario.getFormulaVersion(),
                scenario.getBaselineSnapshot(),
                scenario.getAssumptions(),
                scenario.getLimitations(),
                scenario.getFormulaVersion() == null ? List.of() : results.list(scenario.getId())
        );
    }
}
