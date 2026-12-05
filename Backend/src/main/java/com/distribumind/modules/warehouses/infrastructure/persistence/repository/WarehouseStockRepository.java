package com.distribumind.modules.warehouses.infrastructure.persistence.repository;

import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.util.*;

public interface WarehouseStockRepository extends Repository<com.distribumind.modules.warehouses.domain.model.Warehouse, UUID> {
    @Query(value = """
        SELECT p.id AS productId, p.sku AS sku, p.name AS productName, sb.quantity AS quantity
        FROM stock_balances sb JOIN products p ON p.id = sb.product_id
        WHERE sb.warehouse_id = :warehouseId AND sb.quantity <> 0
        ORDER BY p.name
        """, nativeQuery = true)
    List<WarehouseStockProjection> findStockByWarehouse(@Param("warehouseId") UUID warehouseId);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM stock_balances WHERE warehouse_id = :warehouseId AND quantity <> 0)", nativeQuery = true)
    boolean hasAnyStock(@Param("warehouseId") UUID warehouseId);

    interface WarehouseStockProjection {
        UUID getProductId(); String getSku(); String getProductName(); BigDecimal getQuantity();
    }
}
