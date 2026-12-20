package com.distribumind.modules.planning.presentation.controller;

import com.distribumind.modules.planning.application.service.ForecastService;
import com.distribumind.modules.planning.presentation.dto.ForecastDtos.*;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inventory/forecast")
@PreAuthorize("hasAnyRole('MANAGER','PURCHASING','SUPER_ADMIN','WAREHOUSE')")
public class ForecastController {
    private final ForecastService service;

    public ForecastController(ForecastService service) {
        this.service = service;
    }

    @GetMapping("/options")
    public Options options() {
        return service.options();
    }

    @PostMapping
    public Response forecast(@Valid @RequestBody Request request) {
        return service.forecast(request);
    }
}

