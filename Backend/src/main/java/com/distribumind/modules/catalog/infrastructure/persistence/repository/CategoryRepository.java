// package com.distribumind.modules.catalog.infrastructure.persistence.repository;
// import com.distribumind.modules.catalog.domain.model.Category;
// import org.springframework.data.jpa.repository.JpaRepository;
// import java.util.UUID;
// public interface CategoryRepository extends JpaRepository<Category, UUID> { boolean existsByNameIgnoreCaseAndParent_Id(String name, UUID parentId); }




package com.distribumind.modules.catalog.infrastructure.persistence.repository;

import com.distribumind.modules.catalog.domain.model.Category;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface CategoryRepository
        extends JpaRepository<Category, UUID> {

    @Query("""
        SELECT CASE WHEN COUNT(c) > 0 THEN TRUE ELSE FALSE END
        FROM Category c
        WHERE LOWER(c.name) = LOWER(:name)
          AND (
              (:parentId IS NULL AND c.parent IS NULL)
              OR c.parent.id = :parentId
          )
    """)
    boolean existsWithNameAndParent(
            @Param("name") String name,
            @Param("parentId") UUID parentId
    );

    @Query("""
        SELECT CASE WHEN COUNT(c) > 0 THEN TRUE ELSE FALSE END
        FROM Category c
        WHERE LOWER(c.name) = LOWER(:name)
          AND (
              (:parentId IS NULL AND c.parent IS NULL)
              OR c.parent.id = :parentId
          )
          AND c.id <> :excludedId
    """)
    boolean existsWithNameAndParentExcludingId(
            @Param("name") String name,
            @Param("parentId") UUID parentId,
            @Param("excludedId") UUID excludedId
    );

    boolean existsByParent_IdAndActiveTrue(UUID parentId);
}
