package com.distribumind.modules.warehouses.infrastructure.persistence.repository;

import com.distribumind.modules.warehouses.domain.model.Warehouse;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface WarehouseRepository extends JpaRepository<Warehouse, UUID> {
    @Query("select new com.distribumind.modules.warehouses.application.service.WarehouseService$SiteOption(w.id,w.code,w.name) from Warehouse w where w.active=true and w.operationalActive=true order by w.name,w.id")
    List<com.distribumind.modules.warehouses.application.service.WarehouseService.SiteOption> findOperationalOptions();
    boolean existsByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCaseAndIdNot(String code, UUID id);
    List<Warehouse> findAllByOrderByNameAsc();
    List<Warehouse> findAllByIdInOrderByNameAsc(Collection<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Warehouse w where w.id = :id")
    Optional<Warehouse> findByIdForUpdate(@Param("id") UUID id);

    Optional<Warehouse> findByIdAndActiveTrue(UUID id);
}
