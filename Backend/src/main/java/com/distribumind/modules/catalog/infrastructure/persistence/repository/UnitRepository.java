// package com.distribumind.modules.catalog.infrastructure.persistence.repository;
// import java.util.UUID;

// import org.springframework.data.jpa.repository.JpaRepository;

// import com.distribumind.modules.catalog.domain.model.Unit;
// public interface UnitRepository extends JpaRepository<Unit, UUID> { boolean existsByCodeIgnoreCase(String code); }



package com.distribumind.modules.catalog.infrastructure.persistence.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.distribumind.modules.catalog.domain.model.Unit;

public interface UnitRepository
        extends JpaRepository<Unit, UUID> {

    boolean existsByCodeIgnoreCase(String code);
}
