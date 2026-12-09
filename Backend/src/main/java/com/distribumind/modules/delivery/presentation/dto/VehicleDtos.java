package com.distribumind.modules.delivery.presentation.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public final class VehicleDtos {
    private VehicleDtos() {}

    public record VehicleRequest(
            @NotBlank @Size(max = 30) String registrationNumber,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 11, fraction = 3) BigDecimal capacity,
            @NotBlank @Size(max = 20) String capacityUnit,
            Boolean active,
            @DecimalMin(value = "0", inclusive = false) @Digits(integer = 11, fraction = 3) BigDecimal volumeCapacityM3) {}

    public record VehicleResponse(UUID id, String registrationNumber,
                                  BigDecimal capacity, String capacityUnit,
                                  boolean active, BigDecimal volumeCapacityM3) {}
}
