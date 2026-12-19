package com.distribumind.modules.audit.presentation.controller;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.audit.domain.model.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-events")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','SUPER_ADMIN')")
public class AuditController {
    private final AuditService service;

    public AuditController(AuditService service) {
        this.service = service;
    }

    @GetMapping
    public Page<AuditEvent> list(
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return service.list(pageable);
    }
}
