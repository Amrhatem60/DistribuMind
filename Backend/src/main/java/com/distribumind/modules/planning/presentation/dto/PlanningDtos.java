package com.distribumind.modules.planning.presentation.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class PlanningDtos {
    private PlanningDtos() {}
    public record ReorderLevelRequest(
            @NotNull UUID productId,
            @NotNull UUID warehouseId,
            @NotNull @DecimalMin("0") @Digits(integer = 13, fraction = 3) BigDecimal reorderLevel,
            @DecimalMin("0") @Digits(integer = 13, fraction = 3) BigDecimal targetQuantity
    ) {}
    public record ReorderLevelResponse(UUID productId, UUID warehouseId, BigDecimal reorderLevel, BigDecimal onHand,
                                       boolean lowStock, BigDecimal availableQuantity, BigDecimal targetQuantity,
                                       BigDecimal suggestedReplenishment) {}
    public record DemandPlanRow(UUID productId, String productName, UUID warehouseId, String warehouseName,
                                BigDecimal totalDemand, BigDecimal averageDailyDemand, BigDecimal onHand,
                                BigDecimal suggestedReplenishment, LocalDate from, LocalDate to, int coverageDays,
                                String demandSource, BigDecimal actualInvoicedUnits) {}
}
