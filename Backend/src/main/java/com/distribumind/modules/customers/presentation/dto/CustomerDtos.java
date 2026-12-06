package com.distribumind.modules.customers.presentation.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.UUID;

public final class CustomerDtos {
    private CustomerDtos() {}

    public record CustomerRequest(
            @NotBlank @Size(max=30) String code,
            @NotBlank @Size(max=180) String name,
            @Size(max=150) String contactName,
            @Size(max=30) String phone,
            @Email @Size(max=180) String email,
            @Size(max=2000) String address,
            @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal creditLimit,
            @Min(0) @Max(365) int paymentTermsDays,
            UUID salesRepId
    ) {}

    public record CustomerResponse(
            UUID id, String code, String name, String contactName, String phone,
            String email, String address, BigDecimal creditLimit, int paymentTermsDays,
            UUID salesRepId, boolean active
    ) {}

    public record CreditLimitRequest(
            @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal creditLimit
    ) {}
}
