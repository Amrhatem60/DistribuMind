package com.distribumind.modules.planning.presentation.controller;

import com.distribumind.modules.planning.application.service.ScenarioService;
import com.distribumind.modules.planning.presentation.dto.ScenarioDtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;
import java.util.List;

@RestController
@RequestMapping("/api/v1/scenarios")
public class ScenarioController {
    private final ScenarioService service;

    public ScenarioController(ScenarioService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public ScenarioResponse create(@Valid @RequestBody ScenarioRequest request) {
        return service.create(request);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public List<ScenarioSummary> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public ScenarioResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping("/{id}/run")
    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public ScenarioResponse run(@PathVariable UUID id) {
        return service.run(id);
    }

    @PostMapping("/{id}/explain")
    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public ScenarioResponse explain(@PathVariable UUID id,
                                    @RequestBody(required = false) ScenarioExplainRequest request) {
        return service.explain(id, request);
    }
}
