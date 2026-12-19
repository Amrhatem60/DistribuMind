package com.distribumind.modules.finance.presentation.controller;

import com.distribumind.modules.finance.application.service.CreditExposureService;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CreditExposureController {
    private final CreditExposureService credit;

    public CreditExposureController(CreditExposureService credit) {
        this.credit = credit;
    }

    @GetMapping("/api/v1/customers/{id}/credit-status")
    @PreAuthorize("hasAnyRole('MANAGER','FINANCE','SALES_REP','SUPER_ADMIN')")
    public CreditExposureService.Exposure get(@PathVariable UUID id, Authentication authentication) {
        boolean scoped = authentication.getAuthorities().stream().noneMatch(authority ->
                java.util.Set.of("ROLE_MANAGER", "ROLE_FINANCE", "ROLE_SUPER_ADMIN").contains(authority.getAuthority()));
        return credit.get(id, scoped);
    }
}
