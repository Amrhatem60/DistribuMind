// package com.distribumind.modules.catalog.presentation.dto;
// import java.math.BigDecimal;
// import java.util.UUID;
// public final class CatalogResponses {
//  private CatalogResponses(){}
//  public record UnitResponse(UUID id,String code,String name,boolean allowsDecimal){}
//  public record CategoryResponse(UUID id,String name,String description,UUID parentId,boolean active){}
//  public record ProductResponse(UUID id,String name,String sku,String description,UUID categoryId,String categoryName,UUID unitId,String unitName,String status,BigDecimal weight,BigDecimal volume){}
// }




package com.distribumind.modules.catalog.presentation.dto;

import java.math.BigDecimal;
import java.util.UUID;

public final class CatalogResponses {

    private CatalogResponses() {
    }

    public record UnitResponse(
            UUID id,
            String code,
            String name,
            boolean allowsDecimal
    ) {
    }

    public record CategoryResponse(
            UUID id,
            String name,
            String description,
            UUID parentId,
            boolean active
    ) {
    }

    public record ProductResponse(
            UUID id,
            String name,
            String sku,
            String description,
            UUID categoryId,
            String categoryName,
            UUID unitId,
            String unitName,
            String status,
            BigDecimal weight,
            BigDecimal volume,
            boolean dispatchDimensionsVerified
    ) {
    }
}
