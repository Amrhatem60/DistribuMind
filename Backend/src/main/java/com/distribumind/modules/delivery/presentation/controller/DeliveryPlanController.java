package com.distribumind.modules.delivery.presentation.controller;

import static com.distribumind.modules.delivery.presentation.dto.DeliveryPlanDtos.*;

import com.distribumind.modules.delivery.application.service.DeliveryPlanService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/delivery-plans")
@PreAuthorize("hasAnyRole('MANAGER','DELIVERY','DELIVERY_COORDINATOR','WAREHOUSE','FINANCE','SUPER_ADMIN')")
public class DeliveryPlanController {
    private static final Set<String> GENERAL_READ = Set.of(
            "ROLE_MANAGER", "ROLE_DELIVERY_COORDINATOR", "ROLE_WAREHOUSE", "ROLE_FINANCE", "ROLE_SUPER_ADMIN");
    private final DeliveryPlanService service;

    public DeliveryPlanController(DeliveryPlanService service) { this.service = service; }

    @GetMapping("/ready-shipments")
    @PreAuthorize("hasAnyRole('DELIVERY_COORDINATOR','SUPER_ADMIN')")
    public List<com.distribumind.modules.sales.presentation.dto.ShipmentDtos.Shipment> readyShipments() {
        return service.readyShipments();
    }

    @GetMapping
    public List<Plan> list(Authentication auth, @RequestParam(defaultValue = "0") @Min(0) int page,
                           @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size,
                           @RequestParam(required = false) String status) {
        return service.list(assignedOnly(auth), status, page, size);
    }

    @GetMapping("/{id}")
    public Plan get(@PathVariable UUID id, Authentication auth) { return service.get(id, assignedOnly(auth)); }

    @GetMapping("/drivers")
    @PreAuthorize("hasAnyRole('MANAGER','DELIVERY_COORDINATOR','SUPER_ADMIN')")
    public List<Driver> drivers() { return service.drivers(); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('DELIVERY_COORDINATOR','SUPER_ADMIN')")
    public Plan create(@Valid @RequestBody PlanRequest request) { return service.create(request); }

    @PostMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('DELIVERY_COORDINATOR','SUPER_ADMIN')")
    public Plan assign(@PathVariable UUID id) { return service.assign(id); }

    @PostMapping("/{id}/dispatch")
    @PreAuthorize("hasAnyRole('DELIVERY_COORDINATOR','SUPER_ADMIN')")
    public Plan dispatch(@PathVariable UUID id) { return service.dispatch(id); }

    @PatchMapping("/{id}/stops/{stopId}")
    @PreAuthorize("hasAnyRole('DELIVERY','SUPER_ADMIN')")
    public Plan stop(@PathVariable UUID id, @PathVariable UUID stopId, @Valid @RequestBody StopUpdate request) {
        return service.finishStop(id, stopId, request);
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('DELIVERY_COORDINATOR','SUPER_ADMIN')")
    public Plan complete(@PathVariable UUID id, @Valid @RequestBody(required = false) CompletionRequest request) {
        return service.complete(id, request);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('DELIVERY_COORDINATOR','SUPER_ADMIN')")
    public Plan cancel(@PathVariable UUID id) { return service.cancel(id); }

    private boolean assignedOnly(Authentication auth) {
        return auth.getAuthorities().stream().noneMatch(authority -> GENERAL_READ.contains(authority.getAuthority()));
    }
}
