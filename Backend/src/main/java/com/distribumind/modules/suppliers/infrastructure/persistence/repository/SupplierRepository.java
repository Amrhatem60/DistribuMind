package com.distribumind.modules.suppliers.infrastructure.persistence.repository;

import com.distribumind.modules.suppliers.domain.model.Supplier;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface SupplierRepository extends JpaRepository<Supplier,UUID> {
    boolean existsByTaxNumberIgnoreCase(String taxNumber);
    boolean existsByTaxNumberIgnoreCaseAndIdNot(String taxNumber,UUID id);
    Page<Supplier> findByNameContainingIgnoreCaseOrContactPersonContainingIgnoreCaseOrEmailContainingIgnoreCase(String name,String contact,String email,Pageable pageable);
}
