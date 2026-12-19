package com.distribumind.modules.planning.presentation.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ForecastDtos {
    private ForecastDtos() {}

    public enum Frequency { DAILY, WEEKLY }

    public record Request(@NotNull UUID productId, UUID warehouseId, @NotNull LocalDate from,
                          @NotNull LocalDate to, @NotNull Frequency frequency, int horizon,
                          @Min(1) @Max(90) Integer leadTimeDays,
                          @DecimalMin("50") @DecimalMax("99") BigDecimal serviceLevel,
                          @DecimalMin(value = "0", inclusive = false) @DecimalMax("1000000000") BigDecimal orderingCost,
                          @DecimalMin(value = "0", inclusive = false) @DecimalMax("1000000000") BigDecimal holdingCost) {}

    public record Product(UUID id, String sku, String name, String unit) {}
    public record Warehouse(UUID id, String name) {}
    public record Options(List<Product> products, List<Warehouse> warehouses, LocalDate latestHistoryDate) {}
    public record Stock(BigDecimal onHand, BigDecimal reserved, BigDecimal available, int balances, int sites) {}
    public record Observation(String date, BigDecimal quantity) {}
    public record DayEvidence(String date, boolean observed, boolean zeroIssues, boolean depleted, boolean depletionUnverified) {}
    public record Quality(int observedDays, int missingDays, int depletionDays, int depletionUnknownDays) {}
    public record Commitments(BigDecimal openDemand, BigDecimal reservedForOpenDemand,
                              BigDecimal unreservedDemand, BigDecimal authorizedIncoming,
                              BigDecimal datedThroughHorizon) {}
    public record Sample(Product product, List<Warehouse> warehouses, LocalDate stockAsOf, Stock inventory,
                         Quality quality, List<Observation> observations, List<DayEvidence> coverage,
                         Commitments commitments) {}
    public record EoqAdvice(BigDecimal annualizedDemand, BigDecimal orderQuantity, BigDecimal annualCost) {}
    public record Response(String target, Product product, List<Warehouse> warehouses, LocalDate stockAsOf,
                           Stock inventory, Quality quality, List<String> limitations, JsonNode result, EoqAdvice eoq,
                           List<DayEvidence> coverage, Commitments commitments) {}
}

