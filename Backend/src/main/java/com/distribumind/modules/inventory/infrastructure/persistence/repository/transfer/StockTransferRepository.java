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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM StockTransfer t WHERE t.id = :id")
    Optional<StockTransfer> findByIdForUpdate(@Param("id") UUID id);
}