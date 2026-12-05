package com.distribumind.modules.audit.application.service;

import com.distribumind.modules.audit.domain.model.AuditEvent;
import com.distribumind.modules.audit.infrastructure.persistence.repository.AuditEventRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class AuditService {
    private final AuditEventRepository events;

    public AuditService(AuditEventRepository events) {
        this.events = events;
    }

    public AuditEvent record(UUID userId, String action, String entityType,
                             String entityId, String summary) {
        return events.save(new AuditEvent(
                userId, action, entityType, entityId, summary, null, null));
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> list(Pageable pageable) {
        return events.findAll(pageable);
    }
}
