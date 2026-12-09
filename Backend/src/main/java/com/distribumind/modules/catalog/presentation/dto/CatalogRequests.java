// package com.distribumind.modules.catalog.presentation.dto;
// import jakarta.validation.constraints.*;
// import java.math.BigDecimal;
// import java.util.UUID;
// public final class CatalogRequests {
//  private CatalogRequests(){}
//  public record UnitRequest(@NotBlank @Size(max=30) String code,@NotBlank @Size(max=80) String name,boolean allowsDecimal){}
//  public record CategoryRequest(@NotBlank @Size(max=100) String name,@Size(max=500) String description,UUID parentId){}
//  public record ProductRequest(@NotBlank @Size(max=150) String name,@NotBlank @Size(max=60) String sku,@Size(max=1000) String description,@NotNull UUID categoryId,@NotNull UUID unitId,@DecimalMin("0.0") BigDecimal weight,@DecimalMin("0.0") BigDecimal volume){}
//  public record StatusRequest(@NotBlank @Pattern(regexp="ACTIVE|INACTIVE") String status){}
// }



package com.distribumind.modules.catalog.presentation.dto;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class CatalogRequests {

    private CatalogRequests() {
    }

    public record UnitRequest(

            @NotBlank
            @Size(max = 30)
            String code,

            @NotBlank
            @Size(max = 80)
            String name,

            boolean allowsDecimal

    ) {
    }

    public record CategoryRequest(

            @NotBlank
            @Size(max = 100)
            String name,

            @Size(max = 500)
            String description,

            UUID parentId

    ) {
    }

    public record ProductRequest(

            @NotBlank
            @Size(max = 150)
            String name,

            @NotBlank
            @Size(max = 60)
            String sku,

            @Size(max = 1000)
            String description,

            @NotNull
            UUID categoryId,

            @NotNull
            UUID unitId,

            @DecimalMin("0.0")
            @Digits(integer = 9, fraction = 3)
            BigDecimal weight,

            @DecimalMin("0.0")
            @Digits(integer = 9, fraction = 3)
            BigDecimal volume,
            Boolean dispatchDimensionsVerified

    ) {
    }

    public record StatusRequest(

            @NotBlank
            @Pattern(regexp = "ACTIVE|INACTIVE")
            String status

    ) {
    }
}
