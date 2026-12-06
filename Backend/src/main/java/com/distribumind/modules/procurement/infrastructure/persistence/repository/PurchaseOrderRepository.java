package com.distribumind.modules.procurement.infrastructure.persistence.repository;
import com.distribumind.modules.procurement.domain.model.PurchaseOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;
public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder,UUID> {
 boolean existsByPoNumber(String poNumber);
 @EntityGraph(attributePaths={"supplier","items","items.product"})
 @Query("select po from PurchaseOrder po where po.id = :id") Optional<PurchaseOrder> findDetailedById(@Param("id") UUID id);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select po from PurchaseOrder po where po.id = :id")
 Optional<PurchaseOrder> findDetailedByIdForUpdate(@Param("id") UUID id);
 @EntityGraph(attributePaths={"supplier"}) Page<PurchaseOrder> findAll(Pageable pageable);
}
