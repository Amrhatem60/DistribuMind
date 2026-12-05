// package com.distribumind.modules.analytics.presentation.dto;
// import java.math.BigDecimal;
// import java.time.LocalDate;
// import java.util.UUID;
// public final class InventoryAnalyticsDtos {
//  private InventoryAnalyticsDtos() {}
//  public record TurnoverMetric(String metric, BigDecimal value, String status, String formula, String explanation, LocalDate from, LocalDate to) {}
//  public record StockoutFrequencyRow(UUID productId, String productName, UUID warehouseId, String warehouseName, long depletionEvents, String interpretation, LocalDate from, LocalDate to) {}
//  public record ForecastActualRow(UUID productId, String productName, UUID warehouseId, String warehouseName, BigDecimal forecastDemand, BigDecimal actualDemand, BigDecimal variance, LocalDate from, LocalDate to, String basis) {}
// }






package com.distribumind.modules.analytics.presentation.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class InventoryAnalyticsDtos {

    private InventoryAnalyticsDtos() {
    }

    public record TurnoverMetric(
            String metric,
            BigDecimal value,
            String status,
            String formula,
            String explanation,
            LocalDate from,
            LocalDate to
    ) {
    }

    public record StockoutFrequencyRow(
            UUID productId,
            String productName,
            UUID warehouseId,
            String warehouseName,
            long depletionEvents,
            String interpretation,
            LocalDate from,
            LocalDate to
    ) {
    }

    public record ForecastActualRow(
            UUID productId,
            String productName,
            UUID warehouseId,
            String warehouseName,
            BigDecimal forecastDemand,
            BigDecimal actualDemand,
            BigDecimal variance,
            LocalDate from,
            LocalDate to,
            String basis
    ) {
    }
}
