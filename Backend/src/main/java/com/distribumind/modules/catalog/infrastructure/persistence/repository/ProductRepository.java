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

    @org.springframework.data.jpa.repository.Query("""
            select p from Product p where p.status = 'ACTIVE' and
                (locate(lower(:query),lower(p.name)) > 0 or locate(lower(:query),lower(p.sku)) > 0 or :query = '')
            """)
    Page<Product> findActiveProducts(@org.springframework.data.repository.query.Param("query") String query,
                                     Pageable pageable);
}
