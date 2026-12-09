package com.distribumind.modules.warehouses.presentation.dto;

import java.time.Instant;
import java.util.UUID;

public final class WarehouseResponses {
    private WarehouseResponses() {}
    public record WarehouseResponse(UUID id, String code, String name, String address,
        String city, String description, boolean active, boolean operationalActive, Instant createdAt, Instant updatedAt) {}
}
