// package com.distribumind.modules.inventory.presentation.dto;
// import jakarta.validation.constraints.*;import java.math.BigDecimal;import java.time.Instant;import java.util.UUID;
// public final class InventoryDtos {private InventoryDtos(){}
//  public record AdjustmentRequest(@NotNull UUID productId,@NotNull UUID warehouseId,@NotNull @DecimalMin(value="0.001") BigDecimal quantity,@NotNull AdjustmentDirection direction,@NotBlank @Size(max=500) String reason){}
//  public enum AdjustmentDirection { IN, OUT }
//  public record StockMovementResponse(UUID id,UUID productId,UUID warehouseId,String movementType,BigDecimal quantityDelta,String referenceType,UUID referenceId,String reason,Instant createdAt){}
//  public record StockBalanceResponse(UUID productId,UUID warehouseId,BigDecimal quantity){}
// }


package com.distribumind.modules.inventory.presentation.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record AdjustmentRequest(

            @NotNull
            UUID productId,

            @NotNull
            UUID warehouseId,

            @NotNull
            @DecimalMin(value = "0.001")
            @Digits(integer = 13, fraction = 3)
            BigDecimal quantity,

            @NotNull
            AdjustmentDirection direction,

            @NotBlank
            @Size(max = 500)
            String reason

    ) {
    }

    public enum AdjustmentDirection {
        IN,
        OUT
    }

    public record StockMovementResponse(
            UUID id,
            UUID productId,
            UUID warehouseId,
            String movementType,
            BigDecimal quantityDelta,
            String referenceType,
            UUID referenceId,
            String reason,
            Instant createdAt
    ) {
    }

    public record AvailabilityResponse(UUID productId, UUID warehouseId, BigDecimal availableQuantity) {}

    public record StockBalanceResponse(
            UUID productId,
            UUID warehouseId,
            BigDecimal quantity,
            BigDecimal reservedQuantity,
            BigDecimal availableQuantity,
            BigDecimal averageCost,
            boolean averageCostKnown,
            BigDecimal carryingValue,
            BigDecimal knownValueSubtotal,
            String valuationState,
            String valuationHold
    ) {
    }
}
