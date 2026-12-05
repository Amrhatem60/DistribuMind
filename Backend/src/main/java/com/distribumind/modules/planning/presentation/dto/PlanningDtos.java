package com.distribumind.modules.planning.presentation.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class PlanningDtos {
    private PlanningDtos() {}
    public record ReorderLevelRequest(UUID productId, UUID warehouseId, BigDecimal reorderLevel) {}
    public record ReorderLevelResponse(UUID productId, UUID warehouseId, BigDecimal reorderLevel, BigDecimal onHand, boolean lowStock) {}
    public record DemandPlanRow(UUID productId, String productName, UUID warehouseId, String warehouseName,
                                BigDecimal totalDemand, BigDecimal averageDailyDemand, BigDecimal onHand,
                                BigDecimal suggestedReplenishment, LocalDate from, LocalDate to, int coverageDays,
                                String demandSource) {}
}
