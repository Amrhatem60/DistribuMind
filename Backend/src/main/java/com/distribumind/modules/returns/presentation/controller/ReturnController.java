package com.distribumind.modules.returns.presentation.controller;

import static com.distribumind.modules.returns.presentation.dto.ReturnDtos.*;

import com.distribumind.modules.returns.application.service.ReturnService;
import com.distribumind.modules.finance.api.ReturnBilling.InvoiceReference;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/returns")
@PreAuthorize("hasAnyRole('MANAGER','FINANCE','WAREHOUSE','SALES_REP','SUPER_ADMIN')")
public class ReturnController {
    private final ReturnService service;

    public ReturnController(ReturnService service) { this.service = service; }

    @GetMapping
    public List<ReturnRecord> list(Authentication auth) { return service.list(scoped(auth)); }

    @GetMapping("/{id}")
    public ReturnRecord get(@PathVariable UUID id, Authentication auth) { return service.get(id, scoped(auth)); }

    @GetMapping("/eligible-invoices")
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public List<InvoiceReference> eligibleInvoices(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.eligibleInvoices(page, size);
    }

    @GetMapping("/eligible-invoices/{id}")
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public List<EligibleLine> eligibleLines(@PathVariable UUID id) { return service.eligibleLines(id); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public ReturnRecord create(@Valid @RequestBody Request request) { return service.create(request); }

    @PostMapping("/{id}/inspect")
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public ReturnRecord inspect(@PathVariable UUID id, @Valid @RequestBody Inspection inspection) {
        return service.inspect(id, inspection);
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public ReturnRecord approve(@PathVariable UUID id) { return service.approve(id); }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public ReturnRecord receive(@PathVariable UUID id) { return service.receive(id); }

    private boolean scoped(Authentication auth) {
        return auth.getAuthorities().stream().noneMatch(authority ->
                Set.of("ROLE_MANAGER", "ROLE_FINANCE", "ROLE_WAREHOUSE", "ROLE_SUPER_ADMIN").contains(authority.getAuthority()));
    }
}
