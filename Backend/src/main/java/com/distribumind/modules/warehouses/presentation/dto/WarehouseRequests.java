package com.distribumind.modules.warehouses.presentation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class WarehouseRequests {
    private WarehouseRequests() {}
    public record CreateWarehouseRequest(
        @NotBlank @Size(max=30) String code,
        @NotBlank @Size(max=120) String name,
        @NotBlank @Size(max=250) String address,
        @Size(max=100) String city,
        @Size(max=1000) String description
    ) {}
    public record UpdateWarehouseRequest(
        @NotBlank @Size(max=120) String name,
        @NotBlank @Size(max=250) String address,
        @Size(max=100) String city,
        @Size(max=1000) String description
    ) {}
    public record WarehouseStatusRequest(boolean active) {}
}
