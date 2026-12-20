package com.distribumind.modules.warehouses.presentation.controller;

import com.distribumind.modules.warehouses.application.service.WarehouseOrganizationService;
import com.distribumind.modules.warehouses.application.service.WarehouseOrganizationService.Assignment;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/warehouses/{warehouseId}")
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
public class WarehouseOrganizationController {
    private final WarehouseOrganizationService organization;

    public WarehouseOrganizationController(WarehouseOrganizationService organization) {
        this.organization = organization;
    }

    @GetMapping("/assignments")
    public List<Assignment> assignments(@PathVariable UUID warehouseId) {
        return organization.history(warehouseId);
    }

    @PostMapping("/assignments")
    public List<Assignment> assign(@PathVariable UUID warehouseId, @Valid @RequestBody Assign request) {
        return organization.assignMember(warehouseId, request.userId(), request.reason());
    }

    @PutMapping("/primary-manager")
    public List<Assignment> primary(@PathVariable UUID warehouseId, @Valid @RequestBody Assign request) {
        return organization.assignPrimary(warehouseId, request.userId(), request.expectedAssignmentId(),
                request.reason());
    }

    @PostMapping("/assignments/{assignmentId}/revoke")
    public List<Assignment> revoke(@PathVariable UUID warehouseId, @PathVariable UUID assignmentId,
                                   @Valid @RequestBody Reason request) {
        return organization.revoke(warehouseId, assignmentId, request.reason());
    }

    @PutMapping("/operational-status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void status(@PathVariable UUID warehouseId, @Valid @RequestBody Status request) {
        organization.setOperational(warehouseId, request.active(), request.reason());
    }

    public record Assign(@NotNull UUID userId, UUID expectedAssignmentId, @NotBlank @Size(max = 500) String reason) {}
    public record Reason(@NotBlank @Size(max = 500) String reason) {}
    public record Status(@NotNull Boolean active, @NotBlank @Size(max = 500) String reason) {}
}
