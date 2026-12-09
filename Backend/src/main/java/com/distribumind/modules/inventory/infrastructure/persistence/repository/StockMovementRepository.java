package com.distribumind.modules.inventory.infrastructure.persistence.repository;
import com.distribumind.modules.inventory.domain.model.StockMovement;
import com.distribumind.modules.inventory.domain.model.StockMovementType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
import java.util.List;
public interface StockMovementRepository extends JpaRepository<StockMovement,UUID> {
 @org.springframework.data.jpa.repository.Query("""
     SELECT m FROM StockMovement m WHERE m.productId=coalesce(:productId,m.productId)
       AND m.warehouseId=coalesce(:warehouseId,m.warehouseId)
       AND (:oversight=true OR m.warehouseId IN :sites)
     """)
 Page<StockMovement> findScoped(UUID productId, UUID warehouseId, List<UUID> sites, boolean oversight, Pageable pageable);
 Page<StockMovement> findByProductIdAndWarehouseId(UUID productId,UUID warehouseId,Pageable pageable);
 Page<StockMovement> findByProductId(UUID productId,Pageable pageable);
 Page<StockMovement> findByWarehouseId(UUID warehouseId,Pageable pageable);
 List<StockMovement> findByReferenceTypeAndReferenceIdAndMovementTypeOrderByProductId(
         String referenceType, UUID referenceId, StockMovementType movementType);
}
