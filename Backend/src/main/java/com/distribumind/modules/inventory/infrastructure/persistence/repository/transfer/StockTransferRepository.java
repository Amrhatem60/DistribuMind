// package com.distribumind.modules.inventory.infrastructure.persistence.repository.transfer;
// import com.distribumind.modules.inventory.domain.model.transfer.StockTransfer;
// import org.springframework.data.jpa.repository.JpaRepository;
// import java.util.UUID;
// public interface StockTransferRepository extends JpaRepository<StockTransfer,UUID> {}


package com.distribumind.modules.inventory.infrastructure.persistence.repository.transfer;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.distribumind.modules.inventory.domain.model.transfer.StockTransfer;

import jakarta.persistence.LockModeType;

public interface StockTransferRepository
        extends JpaRepository<StockTransfer, UUID> {

    @Query(value = """
            SELECT t.* FROM stock_transfers t WHERE EXISTS (SELECT 1 FROM current_warehouse_assignments a
              WHERE a.user_id=:actor AND a.warehouse_id IN(t.source_warehouse_id,t.destination_warehouse_id))
            ORDER BY t.created_at DESC,t.id
            """, nativeQuery=true)
    java.util.List<StockTransfer> findForActor(UUID actor);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM StockTransfer t WHERE t.id = :id")
    Optional<StockTransfer> findByIdForUpdate(@Param("id") UUID id);
}