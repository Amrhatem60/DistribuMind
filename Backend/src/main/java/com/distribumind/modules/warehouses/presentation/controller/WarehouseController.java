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
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE')")
    public WarehouseResponse create(@Valid @RequestBody CreateWarehouseRequest r) { return service.create(r); }
    @GetMapping public List<WarehouseResponse> list() { return service.list(); }
    @GetMapping("/{id}") public WarehouseResponse get(@PathVariable UUID id) { return service.get(id); }
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE')")
    public WarehouseResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateWarehouseRequest r) { return service.update(id, r); }
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE')")
    public WarehouseResponse status(@PathVariable UUID id, @RequestParam boolean active) { return service.setActive(id, active); }
    @GetMapping("/{id}/stock") public List<WarehouseStockResponse> stock(@PathVariable UUID id) { return service.getStock(id); }
}
