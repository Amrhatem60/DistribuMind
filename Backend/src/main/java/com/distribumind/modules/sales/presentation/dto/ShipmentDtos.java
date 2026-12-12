package com.distribumind.modules.sales.presentation.dto;

import com.distribumind.modules.sales.presentation.dto.FulfilmentDtos.IssueLine;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class ShipmentDtos {
    private ShipmentDtos() {}

    public record PickRequest(@NotEmpty List<@NotNull @Valid IssueLine> items,
                              @Size(max = 1000) String shortageReason, Long expectedVersion) {}

    public record Shipment(UUID id, UUID orderId, String orderNumber, UUID customerId, UUID warehouseId, String status,
                           String shortageReason, List<Line> lines) {}

    public record Line(UUID orderItemId, UUID productId, BigDecimal quantity) {}
}
