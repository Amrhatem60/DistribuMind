package com.distribumind.modules.returns.presentation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ReturnDtos {
    private ReturnDtos() {}

    public record Request(@NotNull UUID invoiceId, @NotBlank @Size(max = 1000) String reason,
                          @NotEmpty List<@NotNull @Valid RequestLine> items) {}
    public record RequestLine(@NotNull UUID fulfilmentItemId,
                              @NotNull @DecimalMin("0.001") @Digits(integer = 11, fraction = 3) BigDecimal quantity) {}
    public record Inspection(@NotEmpty List<@NotNull @Valid InspectionLine> items) {}
    public record InspectionLine(@NotNull UUID returnItemId, @NotNull Disposition disposition,
                                 UUID warehouseId, @Size(max = 1000) String notes) {}
    public enum Disposition { RESTOCKABLE, DAMAGED, REJECTED }
    public record ReturnRecord(UUID id, String number, UUID customerId, UUID orderId, UUID invoiceId,
                               String status, String reason, Instant createdAt, List<ReturnLine> items) {}
    public record ReturnLine(UUID id, UUID fulfilmentItemId, UUID productId, UUID orderItemId, BigDecimal quantity,
                             String disposition, UUID warehouseId, String notes) {}
    public record EligibleLine(UUID fulfilmentItemId, UUID productId, BigDecimal remaining) {}
}
