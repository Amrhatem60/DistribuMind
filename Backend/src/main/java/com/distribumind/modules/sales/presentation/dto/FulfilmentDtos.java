package com.distribumind.modules.sales.presentation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class FulfilmentDtos {
    private FulfilmentDtos() {}

    public record IssueRequest(@NotEmpty List<@NotNull @Valid IssueLine> items,
                               @jakarta.validation.constraints.PositiveOrZero Long expectedVersion) {
        public IssueRequest(List<IssueLine> items) { this(items, null); }
    }

    public record IssueLine(@NotNull UUID orderItemId,
                            @NotNull @DecimalMin("0.001") @Digits(integer = 11, fraction = 3) BigDecimal quantity) {}

    public record Fulfilment(UUID id, String number, UUID orderId, UUID warehouseId, Instant postedAt,
                             String status, List<FulfilmentLine> items) {}

    public record FulfilmentLine(UUID id, UUID orderItemId, UUID productId, BigDecimal quantity,
                                 BigDecimal unitCost) {}
}
