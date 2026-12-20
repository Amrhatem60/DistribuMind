package com.distribumind.modules.warehouses.presentation.controller;

import com.distribumind.modules.warehouses.presentation.dto.WarehouseRequests.*;
import com.distribumind.modules.warehouses.presentation.dto.WarehouseResponses.WarehouseResponse;
import com.distribumind.modules.warehouses.presentation.dto.WarehouseStockResponse;
import com.distribumind.modules.warehouses.application.service.WarehouseService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.*;

@RestController @RequestMapping("/api/v1/warehouses")
public class WarehouseController {
    private final WarehouseService service;
    public WarehouseController(WarehouseService service) { this.service = service; }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public WarehouseResponse create(@Valid @RequestBody CreateWarehouseRequest r) { return service.create(r); }
    @GetMapping public List<WarehouseResponse> list() { return service.list(); }
    @GetMapping("/assigned")
    @PreAuthorize("hasAnyRole('PURCHASING','WAREHOUSE','DELIVERY_COORDINATOR')")
    public List<WarehouseResponse> assigned() { return service.assignedWarehouses(); }

    @GetMapping("/operational-options")
    @PreAuthorize("hasAnyRole('SALES_REP','WAREHOUSE','MANAGER','FINANCE','SUPER_ADMIN')")
    public List<WarehouseService.SiteOption> options() { return service.operationalOptions(); }
    @GetMapping("/{id}") public WarehouseResponse get(@PathVariable UUID id) { return service.get(id); }
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public WarehouseResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateWarehouseRequest r) { return service.update(id, r); }
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public WarehouseResponse status(@PathVariable UUID id, @RequestParam boolean active) { return service.setActive(id, active); }
    @GetMapping("/{id}/stock")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE','FINANCE','SUPER_ADMIN')")
    public List<WarehouseStockResponse> stock(@PathVariable UUID id) { return service.getStock(id); }
}
