// package com.distribumind.modules.inventory.infrastructure.persistence.repository;
// import org.springframework.data.jpa.repository.*;
// import org.springframework.data.repository.query.Param;
// import java.math.BigDecimal;import java.util.*;
// public interface InventoryBalanceRepository extends JpaRepository<BalanceRow,UUID> {
//  @Modifying @Query(value="""
//  INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,updated_at)
//  SELECT :id,:productId,:warehouseId,:delta,now() WHERE :delta >= 0
//  ON CONFLICT (product_id,warehouse_id) DO UPDATE
//  SET quantity=stock_balances.quantity + EXCLUDED.quantity, updated_at=now()
//  """,nativeQuery=true)
//  int applyPositiveDelta(@Param("id") UUID id,@Param("productId") UUID productId,@Param("warehouseId") UUID warehouseId,@Param("delta") BigDecimal delta);
//  @Modifying @Query(value="""
//  UPDATE stock_balances SET quantity=quantity + :delta, updated_at=now()
//  WHERE product_id=:productId AND warehouse_id=:warehouseId AND quantity + :delta >= 0
//  """,nativeQuery=true)
//  int applyNegativeDelta(@Param("productId") UUID productId,@Param("warehouseId") UUID warehouseId,@Param("delta") BigDecimal delta);
//  @Query(value="SELECT product_id AS productId, warehouse_id AS warehouseId, quantity AS quantity FROM stock_balances WHERE (:warehouseId IS NULL OR warehouse_id=:warehouseId) AND (:productId IS NULL OR product_id=:productId) ORDER BY warehouse_id,product_id",nativeQuery=true)
//  List<BalanceProjection> findBalances(@Param("warehouseId") UUID warehouseId,@Param("productId") UUID productId);
//  interface BalanceProjection { UUID getProductId(); UUID getWarehouseId(); BigDecimal getQuantity(); }
// }


package com.distribumind.modules.inventory.infrastructure.persistence.repository;

import com.distribumind.modules.inventory.infrastructure.persistence.projection.BalanceRow;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface InventoryBalanceRepository
        extends JpaRepository<BalanceRow, UUID> {

    @Query(value = """
        SELECT
            product_id AS "productId",
            warehouse_id AS "warehouseId",
            quantity AS "quantity",
            reserved_qty AS "reservedQuantity",
            quantity - reserved_qty AS "availableQuantity",
            CASE WHEN valuation_state='KNOWN' THEN round(known_value / nullif(quantity,0),6) END AS "averageCost",
            valuation_state='KNOWN' AS "averageCostKnown",
            CASE WHEN valuation_state = 'KNOWN' OR quantity=0 THEN coalesce(known_value,0) END AS "carryingValue",
            known_value AS "knownValueSubtotal",
            CASE WHEN quantity=0 THEN 'EMPTY' ELSE valuation_state END AS "valuationState"
        FROM stock_balances
        WHERE (cast(:warehouseId AS uuid) IS NULL OR warehouse_id = :warehouseId)
          AND (cast(:productId AS uuid) IS NULL OR product_id = :productId)
          AND (:oversight OR EXISTS (SELECT 1 FROM current_warehouse_assignments a
                WHERE a.user_id = :actor AND a.warehouse_id = stock_balances.warehouse_id))
        ORDER BY warehouse_id, product_id
        """, nativeQuery = true)
    List<BalanceProjection> findBalances(
            @Param("warehouseId") UUID warehouseId,
            @Param("productId") UUID productId, @Param("actor") UUID actor, @Param("oversight") boolean oversight
    );

    interface BalanceProjection {
        UUID getProductId();
        UUID getWarehouseId();
        BigDecimal getQuantity();
        BigDecimal getReservedQuantity();
        BigDecimal getAvailableQuantity();
        BigDecimal getAverageCost();
        boolean getAverageCostKnown();
        BigDecimal getCarryingValue();
        BigDecimal getKnownValueSubtotal();
        String getValuationState();
    }
}