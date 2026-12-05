package com.distribumind.modules.warehouses.presentation.dto;
import java.math.BigDecimal;
import java.util.UUID;
public record WarehouseStockResponse(UUID productId, String sku, String productName, BigDecimal quantity) {}
