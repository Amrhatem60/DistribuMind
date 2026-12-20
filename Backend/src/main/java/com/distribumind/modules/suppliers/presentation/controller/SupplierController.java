package com.distribumind.modules.suppliers.presentation.controller;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.distribumind.modules.suppliers.application.service.SupplierService;
import com.distribumind.modules.suppliers.presentation.dto.SupplierRequests.SupplierRequest;
import com.distribumind.modules.suppliers.presentation.dto.SupplierRequests.SupplierStatusRequest;
import com.distribumind.modules.suppliers.presentation.dto.SupplierResponse;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/v1/suppliers")
public class SupplierController {
    private final SupplierService service;

    public SupplierController(SupplierService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE','SUPER_ADMIN')")
    public Page<SupplierResponse> list(@RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "name") Pageable pageable) {
        return service.list(q, pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('PURCHASING','SUPER_ADMIN')")
    public SupplierResponse create(@Valid @RequestBody SupplierRequest r) {
        return service.create(r);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE','SUPER_ADMIN')")
    public SupplierResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('PURCHASING','SUPER_ADMIN')")
    public SupplierResponse update(@PathVariable UUID id, @Valid @RequestBody SupplierRequest r) {
        return service.update(id, r);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('PURCHASING','SUPER_ADMIN')")
    public SupplierResponse status(@PathVariable UUID id, @Valid @RequestBody SupplierStatusRequest r) {
        return service.setStatus(id, r.active());
    }
}
