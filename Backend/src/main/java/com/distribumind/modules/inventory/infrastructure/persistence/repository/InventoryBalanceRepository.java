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
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface InventoryBalanceRepository
        extends JpaRepository<BalanceRow, UUID> {

    @Modifying
    @Query(value = """
        INSERT INTO stock_balances (
            id,
            product_id,
            warehouse_id,
            quantity,
            updated_at
        )
        SELECT
            :id,
            :productId,
            :warehouseId,
            :delta,
            now()
        WHERE :delta > 0

        ON CONFLICT (product_id, warehouse_id)
        DO UPDATE SET
            quantity = stock_balances.quantity + EXCLUDED.quantity,
            version = stock_balances.version + 1,
            updated_at = now()
        """, nativeQuery = true)
    int applyPositiveDelta(
            @Param("id") UUID id,
            @Param("productId") UUID productId,
            @Param("warehouseId") UUID warehouseId,
            @Param("delta") BigDecimal delta
    );

    @Modifying
    @Query(value = """
        INSERT INTO stock_balances (
            id, product_id, warehouse_id, quantity, updated_at,
            avg_cost, avg_cost_known
        )
        VALUES (
            :id, :productId, :warehouseId, :quantity, now(),
            :unitCost, true
        )
        ON CONFLICT (product_id, warehouse_id)
        DO UPDATE SET
            quantity = stock_balances.quantity + EXCLUDED.quantity,
            avg_cost = CASE
                WHEN stock_balances.quantity = 0 THEN EXCLUDED.avg_cost
                WHEN stock_balances.avg_cost_known THEN
                    round((
                        stock_balances.quantity * stock_balances.avg_cost
                        + EXCLUDED.quantity * EXCLUDED.avg_cost
                    ) / (stock_balances.quantity + EXCLUDED.quantity), 4)
                ELSE stock_balances.avg_cost
            END,
            avg_cost_known = CASE
                WHEN stock_balances.quantity = 0 THEN true
                ELSE stock_balances.avg_cost_known
            END,
            version = stock_balances.version + 1,
            updated_at = now()
        """, nativeQuery = true)
    int applyGoodsReceipt(
            @Param("id") UUID id,
            @Param("productId") UUID productId,
            @Param("warehouseId") UUID warehouseId,
            @Param("quantity") BigDecimal quantity,
            @Param("unitCost") BigDecimal unitCost
    );

    @Modifying
    @Query(value = """
        INSERT INTO stock_balances (
            id, product_id, warehouse_id, quantity, updated_at,
            avg_cost, avg_cost_known
        )
        VALUES (
            :id, :productId, :warehouseId, :quantity, now(),
            COALESCE(:unitCost, 0), :unitCost IS NOT NULL
        )
        ON CONFLICT (product_id, warehouse_id)
        DO UPDATE SET
            quantity = stock_balances.quantity + EXCLUDED.quantity,
            avg_cost = CASE
                WHEN stock_balances.quantity = 0 AND :unitCost IS NOT NULL
                    THEN :unitCost
                ELSE stock_balances.avg_cost
            END,
            avg_cost_known = CASE
                WHEN stock_balances.quantity = 0 AND :unitCost IS NOT NULL
                    THEN true
                ELSE stock_balances.avg_cost_known
            END,
            version = stock_balances.version + 1,
            updated_at = now()
        """, nativeQuery = true)
    int applyTransferIn(
            @Param("id") UUID id,
            @Param("productId") UUID productId,
            @Param("warehouseId") UUID warehouseId,
            @Param("quantity") BigDecimal quantity,
            @Param("unitCost") BigDecimal unitCost
    );

    @Modifying
    @Query(value = """
        UPDATE stock_balances
        SET
            quantity = quantity + :delta,
            version = version + 1,
            updated_at = now()
        WHERE product_id = :productId
          AND warehouse_id = :warehouseId
          AND quantity + :delta >= reserved_qty
        """, nativeQuery = true)
    int applyNegativeDelta(
            @Param("productId") UUID productId,
            @Param("warehouseId") UUID warehouseId,
            @Param("delta") BigDecimal delta
    );

    @Modifying
    @Query(value = """
        UPDATE stock_balances
        SET reserved_qty = reserved_qty + :quantity,
            version = version + 1,
            updated_at = now()
        WHERE product_id = :productId
          AND warehouse_id = :warehouseId
          AND :quantity > 0
          AND quantity - reserved_qty >= :quantity
        """, nativeQuery = true)
    int reserveAvailableStock(
            @Param("productId") UUID productId,
            @Param("warehouseId") UUID warehouseId,
            @Param("quantity") BigDecimal quantity
    );

    @Modifying
    @Query(value = """
        UPDATE stock_balances
        SET reserved_qty = reserved_qty - :quantity,
            version = version + 1,
            updated_at = now()
        WHERE product_id = :productId
          AND warehouse_id = :warehouseId
          AND :quantity > 0
          AND reserved_qty >= :quantity
        """, nativeQuery = true)
    int releaseReservedStock(
            @Param("productId") UUID productId,
            @Param("warehouseId") UUID warehouseId,
            @Param("quantity") BigDecimal quantity
    );

    @Query(value = """
        SELECT *
        FROM stock_balances
        WHERE product_id = :productId
          AND warehouse_id = :warehouseId
        FOR UPDATE
        """, nativeQuery = true)
    java.util.Optional<BalanceRow> lockBalance(
            @Param("productId") UUID productId,
            @Param("warehouseId") UUID warehouseId
    );

    @Query(value = """
        SELECT avg_cost AS "averageCost",
               avg_cost_known AS "averageCostKnown"
        FROM stock_balances
        WHERE product_id = :productId
          AND warehouse_id = :warehouseId
        """, nativeQuery = true)
    java.util.Optional<CostProjection> findCost(
            @Param("productId") UUID productId,
            @Param("warehouseId") UUID warehouseId
    );

    @Query(value = """
        SELECT
            product_id AS "productId",
            warehouse_id AS "warehouseId",
            quantity AS "quantity",
            reserved_qty AS "reservedQuantity",
            quantity - reserved_qty AS "availableQuantity",
            avg_cost AS "averageCost",
            avg_cost_known AS "averageCostKnown"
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
    }

    interface CostProjection {
        BigDecimal getAverageCost();
        boolean getAverageCostKnown();
    }
}