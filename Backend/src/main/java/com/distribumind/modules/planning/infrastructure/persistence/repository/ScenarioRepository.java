package com.distribumind.modules.planning.infrastructure.persistence.repository;

import com.distribumind.modules.planning.domain.model.Scenario;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface ScenarioRepository extends JpaRepository<Scenario, UUID> {
    Optional<Scenario> findFirstByCreatedByAndFormulaVersionIsNotNullOrderBySnapshotAtDescIdAsc(UUID createdBy);
    List<Scenario> findByCreatedByAndFormulaVersionIsNotNullOrderBySnapshotAtDescIdAsc(UUID createdBy, Pageable page);
    Optional<Scenario> findByIdAndCreatedBy(UUID id, UUID createdBy);
    List<Scenario> findByCreatedBy(UUID createdBy, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select scenario from Scenario scenario where scenario.id = :id and scenario.createdBy = :owner")
    Optional<Scenario> lock(@Param("id") UUID id, @Param("owner") UUID owner);
}
