package com.distribumind.modules.inventory.infrastructure.persistence.repository;
import com.distribumind.modules.inventory.domain.model.StockMovement;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface StockMovementRepository extends JpaRepository<StockMovement,UUID> {
 Page<StockMovement> findByProductIdAndWarehouseId(UUID productId,UUID warehouseId,Pageable pageable);
 Page<StockMovement> findByProductId(UUID productId,Pageable pageable);
 Page<StockMovement> findByWarehouseId(UUID warehouseId,Pageable pageable);
}
