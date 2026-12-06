package com.distribumind.modules.audit.infrastructure.persistence.repository;

import com.distribumind.modules.audit.domain.model.AuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {
    @Modifying
    @Transactional
    @Query(value = """
            INSERT INTO audit_events(id,user_id,action,entity_type,entity_id,summary,before_json,after_json,created_at)
            VALUES(:id,:userId,:action,:entityType,:entityId,:summary,
                   CAST(:beforeJson AS jsonb),CAST(:afterJson AS jsonb),now())
            """, nativeQuery = true)
    void insertEvent(@Param("id") UUID id, @Param("userId") UUID userId,
                     @Param("action") String action, @Param("entityType") String entityType,
                     @Param("entityId") String entityId, @Param("summary") String summary,
                     @Param("beforeJson") String beforeJson, @Param("afterJson") String afterJson);
}
