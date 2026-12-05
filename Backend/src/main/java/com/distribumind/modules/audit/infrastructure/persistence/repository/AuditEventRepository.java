package com.distribumind.modules.audit.infrastructure.persistence.repository;

import com.distribumind.modules.audit.domain.model.AuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {}
