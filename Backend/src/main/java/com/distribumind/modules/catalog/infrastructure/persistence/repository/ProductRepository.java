// package com.distribumind.modules.catalog.infrastructure.persistence.repository;
// import com.distribumind.modules.catalog.domain.model.Product;
// import org.springframework.data.domain.Page;
// import org.springframework.data.domain.Pageable;
// import org.springframework.data.jpa.repository.JpaRepository;
// import java.util.UUID;
// public interface ProductRepository extends JpaRepository<Product, UUID> {
//  boolean existsBySkuIgnoreCase(String sku);
//  boolean existsBySkuIgnoreCaseAndIdNot(String sku, UUID id);
//  Page<Product> findByNameContainingIgnoreCaseOrSkuContainingIgnoreCase(String name, String sku, Pageable pageable);
// }




package com.distribumind.modules.catalog.infrastructure.persistence.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.distribumind.modules.catalog.domain.model.Product;

public interface ProductRepository
        extends JpaRepository<Product, UUID> {

    boolean existsBySkuIgnoreCase(String sku);

    boolean existsBySkuIgnoreCaseAndIdNot(
            String sku,
            UUID id
    );

    boolean existsByCategory_IdAndStatus(
            UUID categoryId,
            String status
    );

    Page<Product> findByNameContainingIgnoreCaseOrSkuContainingIgnoreCase(
            String name,
            String sku,
            Pageable pageable
    );
}
