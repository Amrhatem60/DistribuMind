package com.distribumind.modules.delivery.presentation.controller;

import static com.distribumind.modules.delivery.presentation.dto.DeliveryPlanDtos.*;

import com.distribumind.modules.delivery.application.service.DeliveryPlanService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/delivery-plans")
@PreAuthorize("hasAnyRole('MANAGER','DELIVERY','WAREHOUSE','FINANCE')")
public class DeliveryPlanController {
    private final DeliveryPlanService service;

    public DeliveryPlanController(DeliveryPlanService service) { this.service = service; }

    @GetMapping
    public List<Plan> list() { return service.list(); }

    @GetMapping("/{id}")
    public Plan get(@PathVariable UUID id) { return service.get(id); }

    @GetMapping("/drivers")
    @PreAuthorize("hasAnyRole('MANAGER','DELIVERY')")
    public List<Driver> drivers() { return service.drivers(); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('DELIVERY')")
    public Plan create(@Valid @RequestBody PlanRequest request) { return service.create(request); }

    @PostMapping("/{id}/assign")
    @PreAuthorize("hasRole('DELIVERY')")
    public Plan assign(@PathVariable UUID id) { return service.assign(id); }

    @PostMapping("/{id}/dispatch")
    @PreAuthorize("hasAnyRole('MANAGER','DELIVERY')")
    public Plan dispatch(@PathVariable UUID id, @Valid @RequestBody(required = false) DispatchRequest request,
                         Authentication authentication) {
        return service.dispatch(id, request, authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_MANAGER")));
    }

    @PatchMapping("/{id}/stops/{stopId}")
    @PreAuthorize("hasRole('DELIVERY')")
    public Plan stop(@PathVariable UUID id, @PathVariable UUID stopId, @Valid @RequestBody StopUpdate request) {
        return service.finishStop(id, stopId, request);
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasRole('DELIVERY')")
    public Plan complete(@PathVariable UUID id, @Valid @RequestBody(required = false) CompletionRequest request) {
        return service.complete(id, request);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('DELIVERY')")
    public Plan cancel(@PathVariable UUID id) { return service.cancel(id); }
}
