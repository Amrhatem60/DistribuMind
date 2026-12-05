package com.distribumind.modules.warehouses.infrastructure.persistence.repository;

import com.distribumind.modules.warehouses.domain.model.Warehouse;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface WarehouseRepository extends JpaRepository<Warehouse, UUID> {
    boolean existsByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCaseAndIdNot(String code, UUID id);
    List<Warehouse> findAllByOrderByNameAsc();
    Optional<Warehouse> findByIdAndActiveTrue(UUID id);
}
