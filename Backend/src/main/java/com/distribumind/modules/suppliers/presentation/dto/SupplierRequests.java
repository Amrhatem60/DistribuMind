package com.distribumind.modules.suppliers.presentation.dto;

import jakarta.validation.constraints.*;

public final class SupplierRequests {
    private SupplierRequests() {}
    public record SupplierRequest(
        @NotBlank @Size(max=160) String name,
        @Size(max=120) String contactPerson,
        @Email @Size(max=160) String email,
        @Pattern(regexp="^[+0-9() .-]{6,40}$", message="Phone number format is invalid") String phone,
        @Size(max=500) String address,
        @Size(max=80) String taxNumber
    ) {}
    public record SupplierStatusRequest(@NotNull Boolean active) {}
}
