package com.distribumind.modules.planning.presentation.controller;

import com.distribumind.modules.planning.application.service.BusinessSimulation;
import com.distribumind.modules.planning.application.service.ScenarioService;
import com.distribumind.modules.planning.presentation.dto.ScenarioDtos.ScenarioResponse;
import com.distribumind.modules.planning.presentation.dto.SimulationDtos.*;
import com.distribumind.shared.exception.ConflictException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/scenarios/simulation")
@PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
public class SimulationController {
    private final BusinessSimulation simulation;
    private final ScenarioService scenarios;
    private final ObjectMapper json;

    public SimulationController(BusinessSimulation simulation, ScenarioService scenarios, ObjectMapper json) {
        this.simulation = simulation;
        this.scenarios = scenarios;
        this.json = json;
    }

    @PostMapping
    public Result compare(@RequestBody Request request) {
        return simulation.calculate(request);
    }

    @PostMapping("/save")
    @ResponseStatus(HttpStatus.CREATED)
    public ScenarioResponse save(@RequestBody SaveRequest submission) {
        if (submission.name() == null || submission.name().isBlank() || submission.name().strip().length() > 180) {
            throw new ConflictException("Enter a comparison name of up to 180 characters.");
        }
        return scenarios.saveSimulation(submission.name().strip(), submission.request(),
                simulation.calculate(submission.request()), json);
    }
}
