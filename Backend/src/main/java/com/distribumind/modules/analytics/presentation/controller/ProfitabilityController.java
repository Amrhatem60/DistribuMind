package com.distribumind.modules.analytics.presentation.controller;

import com.distribumind.modules.analytics.application.service.ProfitabilityService;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ProfitabilityController {
    private final ProfitabilityService profitability;

    public ProfitabilityController(ProfitabilityService profitability) {
        this.profitability = profitability;
    }

    @GetMapping("/api/v1/analytics/profitability")
    @PreAuthorize("hasAnyRole('MANAGER','FINANCE','SUPER_ADMIN')")
    public ProfitabilityService.Report profitability(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return profitability.report(from, to);
    }
}
