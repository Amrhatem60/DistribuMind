package com.distribumind.modules.pricing.presentation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class PriceListDtos {
    private PriceListDtos() {}

    public record TierRequest(
            @NotNull UUID productId,
            @NotNull @DecimalMin("0") @Digits(integer = 11, fraction = 3) BigDecimal minQty,
            @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal unitPrice) {}

    public record ListRequest(
            @NotBlank @Size(max = 150) String name,
            UUID customerId, LocalDate validFrom, LocalDate validTo,
            @NotNull Boolean active,
            List<@NotNull @Valid TierRequest> items) {}

    public record PriceList(UUID id, String name, String currency, UUID customerId,
                            LocalDate validFrom, LocalDate validTo, boolean active) {}

    public record PriceListDetail(PriceList priceList, List<TierRequest> items) {}

    public record Quote(UUID priceListId, String priceListName, String currency,
                        boolean customerSpecific, BigDecimal minQty, BigDecimal unitPrice) {}
}
