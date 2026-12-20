package com.distribumind.modules.customers.presentation.controller;

import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.customers.presentation.dto.CustomerDtos.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {
    private final CustomerService service;

    public CustomerController(CustomerService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES_REP','FINANCE','PURCHASING','SUPER_ADMIN')")
    public Page<CustomerResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean activeOnly,
            @PageableDefault(size = 20, sort = "name") Pageable pageable) {
        return service.list(q, activeOnly, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES_REP','FINANCE','PURCHASING','SUPER_ADMIN')")
    public CustomerResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP','SUPER_ADMIN')")
    public CustomerResponse create(@Valid @RequestBody CustomerRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP','SUPER_ADMIN')")
    public CustomerResponse update(@PathVariable UUID id,
                                   @Valid @RequestBody CustomerRequest request) {
        return service.update(id, request);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public CustomerResponse status(@PathVariable UUID id,
                                   @RequestParam boolean active) {
        return service.setActive(id, active);
    }

    @PatchMapping("/{id}/credit-limit")
    @PreAuthorize("hasAnyRole('MANAGER','FINANCE','SUPER_ADMIN')")
    public CustomerResponse creditLimit(@PathVariable UUID id, @Valid @RequestBody CreditLimitRequest request) {
        return service.changeCreditLimit(id, request.creditLimit());
    }
}
