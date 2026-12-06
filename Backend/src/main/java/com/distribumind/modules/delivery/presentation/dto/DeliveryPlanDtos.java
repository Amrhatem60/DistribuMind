package com.distribumind.modules.delivery.presentation.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class DeliveryPlanDtos {
    private DeliveryPlanDtos() {}

    public record Driver(UUID id, String name) {}
    public record PlanRequest(@NotNull LocalDate plannedDate, @NotNull UUID vehicleId,
                              @NotNull UUID driverId, @NotEmpty List<@NotNull UUID> orderIds) {}
    public record StopUpdate(@NotNull StopResult result, @Size(max = 180) String proofReference) {}
    public record DispatchRequest(@Size(max = 1000) String overrideReason) {}
    public record CompletionRequest(@DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal deliveryCost) {}
    public enum StopResult { DELIVERED, FAILED }

    public record Plan(UUID id, String number, LocalDate plannedDate, UUID vehicleId, String registration,
                       UUID driverId, String driverName, String status, BigDecimal capacity, String capacityUnit,
                       Instant dispatchedAt, Instant completedAt, List<Stop> stops, BigDecimal deliveryCost) {}
    public record Stop(UUID id, UUID orderId, int sequence, String address, String status, BigDecimal loadKg,
                       Instant deliveredAt, Instant failedAt, String proofReference) {}
}
