package com.distribumind.modules.delivery.presentation.controller;

import com.distribumind.modules.delivery.application.service.VehicleService;
import com.distribumind.modules.delivery.presentation.dto.VehicleDtos.VehicleRequest;
import com.distribumind.modules.delivery.presentation.dto.VehicleDtos.VehicleResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/vehicles")
public class VehicleController {
    private final VehicleService service;
    public VehicleController(VehicleService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("hasAnyRole('MANAGER','DELIVERY_COORDINATOR','SUPER_ADMIN')")
    public List<VehicleResponse> list() { return service.list(); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('DELIVERY_COORDINATOR','SUPER_ADMIN')")
    public VehicleResponse create(@Valid @RequestBody VehicleRequest request) { return service.create(request); }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('DELIVERY_COORDINATOR','SUPER_ADMIN')")
    public VehicleResponse update(@PathVariable UUID id, @Valid @RequestBody VehicleRequest request) {
        return service.update(id, request);
    }
}
