package com.distribumind.modules.planning.infrastructure.persistence.repository;

import com.distribumind.modules.planning.domain.model.Scenario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ScenarioRepository extends JpaRepository<Scenario, UUID> {}
