package com.distribumind.modules.analytics.presentation.controller;

import com.distribumind.modules.analytics.application.service.BusinessIntelligence;
import com.distribumind.modules.finance.application.service.FinancialModels;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/analytics/intelligence")
@PreAuthorize("hasAnyRole('MANAGER','FINANCE','SUPER_ADMIN')")
public class IntelligenceController {
    private final BusinessIntelligence business;
    private final FinancialModels models;

    public IntelligenceController(BusinessIntelligence business, FinancialModels models) {
        this.business = business;
        this.models = models;
    }

    @GetMapping
    public BusinessIntelligence.Report report(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID warehouse,
            @RequestParam(required = false) UUID product,
            @RequestParam(required = false) UUID customer) {
        return business.report(from, to, warehouse, product, customer);
    }

    @PostMapping("/value")
    public FinancialModels.Calculation calculate(@RequestBody FinancialModels.Request request) {
        return models.calculate(request);
    }

    @PostMapping("/early-payment")
    public FinancialModels.EarlyResult early(@RequestBody FinancialModels.EarlyRequest request) {
        return models.early(request);
    }
}
