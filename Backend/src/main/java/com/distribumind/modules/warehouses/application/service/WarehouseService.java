package com.distribumind.modules.warehouses.application.service;

import com.distribumind.shared.exception.ConflictException;
import com.distribumind.modules.warehouses.presentation.dto.WarehouseRequests.*;
import com.distribumind.modules.warehouses.presentation.dto.WarehouseResponses.WarehouseResponse;
import com.distribumind.modules.warehouses.presentation.dto.WarehouseStockResponse;
import com.distribumind.modules.warehouses.domain.model.Warehouse;
import com.distribumind.modules.warehouses.infrastructure.persistence.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service @Transactional
public class WarehouseService {
    private final WarehouseRepository warehouses;
    private final WarehouseStockRepository stock;
    private final WarehouseAccess access;

    public WarehouseService(WarehouseRepository warehouses, WarehouseStockRepository stock, WarehouseAccess access) {
        this.warehouses = warehouses;
        this.stock = stock;
        this.access = access;
    }
    public WarehouseResponse create(CreateWarehouseRequest r) {
        String code = r.code().trim();
        if (warehouses.existsByCodeIgnoreCase(code)) throw new ConflictException("Warehouse code already exists");
        return response(warehouses.save(new Warehouse(code, r.name().trim(), r.address().trim(), clean(r.city()), clean(r.description()))));
    }
    @Transactional(readOnly=true) public List<WarehouseResponse> list() {
        List<Warehouse> records = access.oversight()
            ? warehouses.findAllByOrderByNameAsc()
            : warehouses.findAllByIdInOrderByNameAsc(access.assignedSites());
        return records.stream().map(this::response).toList();
    }
    @Transactional(readOnly=true) public WarehouseResponse get(UUID id) {
        access.requireRead(id);
        return response(find(id));
    }
    public WarehouseResponse update(UUID id, UpdateWarehouseRequest r) {
        Warehouse w = lock(id); w.update(r.name().trim(), r.address().trim(), clean(r.city()), clean(r.description()));
        return response(w);
    }
    public WarehouseResponse setActive(UUID id, boolean active) {
        Warehouse w = lock(id);
        if (!active && w.isActive() && stock.hasAnyStock(id))
            throw new ConflictException("Cannot deactivate a warehouse while it contains stock. Transfer or adjust its stock first.");
        w.setActive(active); return response(w);
    }
    @Transactional(readOnly=true) public List<WarehouseStockResponse> getStock(UUID id) {
        access.requireRead(id);
        find(id);
        return stock.findStockByWarehouse(id).stream()
            .map(x -> new WarehouseStockResponse(x.getProductId(), x.getSku(), x.getProductName(), x.getQuantity())).toList();
    }
    @Transactional(readOnly=true) public Warehouse requireActive(UUID id) {
        return warehouses.findByIdAndActiveTrue(id).orElseThrow(() -> new ConflictException("Warehouse does not exist or is inactive"));
    }
    @Transactional(readOnly=true)
    public List<WarehouseResponse> assignedWarehouses() {
        return warehouses.findAllByIdInOrderByNameAsc(access.assignedSites()).stream().map(this::response).toList();
    }

    public record SiteOption(UUID id,String code,String name) {}
    @Transactional(readOnly=true)
    public List<SiteOption> operationalOptions() {
        var options = warehouses.findOperationalOptions();
        if (access.oversight() || !access.hasRole("WAREHOUSE")) return options;
        var sites = access.assignedSites();
        return options.stream().filter(site -> sites.contains(site.id())).toList();
    }

    private Warehouse find(UUID id) { return warehouses.findById(id).orElseThrow(WarehouseAccess::missing); }
    private Warehouse lock(UUID id) { return warehouses.findByIdForUpdate(id).orElseThrow(WarehouseAccess::missing); }
    private WarehouseResponse response(Warehouse w) { return new WarehouseResponse(w.getId(), w.getCode(), w.getName(), w.getAddress(), w.getCity(), w.getDescription(), w.isActive(), w.isOperationalActive(), w.getCreatedAt(), w.getUpdatedAt()); }
    private String clean(String s) { return s == null || s.isBlank() ? null : s.trim(); }
}
