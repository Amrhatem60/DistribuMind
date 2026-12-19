package com.distribumind.modules.notifications.application.service;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.shared.exception.ConflictException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.*;

@Service
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
public class NotificationDispatchService {
    private static final UUID EMPTY_ID = new UUID(0, 0);
    private final NamedParameterJdbcTemplate jdbc;
    private final CurrentUserFacade currentUser;
    private final AuditService audit;

    public NotificationDispatchService(NamedParameterJdbcTemplate jdbc, CurrentUserFacade currentUser, AuditService audit) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    public enum Priority { NORMAL, HIGH }
    public record Audience(boolean all, @Size(max = 100) List<@NotNull UUID> users,
                           @Size(max = 30) List<@NotBlank @Size(max = 30) String> roles,
                           @Size(max = 100) List<@NotNull UUID> warehouses) {}
    public record Draft(@NotBlank @Size(max = 120) String title, @NotBlank @Size(max = 1000) String message,
                        @NotNull Priority priority, @NotNull @Valid Audience audience) {}
    public record Confirmation(@NotNull UUID requestId, @NotBlank @Size(max = 64) String fingerprint,
                               @NotNull @Valid Draft draft) {}
    public record Recipient(UUID id, String name) {}
    public record Preview(String fingerprint, List<Recipient> recipients) {}
    public record Dispatch(UUID id, String sender, String title, String message,
                           String priority, int recipients, OffsetDateTime createdAt) {}

    @Transactional(readOnly = true)
    public Preview preview(Draft draft) {
        return preview(draft, actor());
    }

    private Preview preview(Draft draft, UUID actor) {
        Audience audience = draft.audience();
        var parameters = new MapSqlParameterSource()
                .addValue("everyone", audience.all()).addValue("users", orDefault(audience.users(), EMPTY_ID))
                .addValue("roles", orDefault(audience.roles(), "")).addValue("sites", orDefault(audience.warehouses(), EMPTY_ID));
        var recipients = jdbc.query("""
                SELECT u.id, u.full_name FROM users u WHERE u.is_active AND NOT u.activation_pending
                  AND (:everyone OR u.id IN (:users)
                       OR EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                                  WHERE ur.user_id = u.id AND r.name IN (:roles))
                       OR EXISTS (SELECT 1 FROM current_warehouse_assignments a JOIN warehouses w ON w.id = a.warehouse_id
                                  WHERE a.user_id = u.id AND w.active AND a.warehouse_id IN (:sites)))
                ORDER BY u.id LIMIT 1001
                """, parameters, (rs, index) -> new Recipient(rs.getObject("id", UUID.class), rs.getString("full_name")));
        if (recipients.size() > 1000) throw new ConflictException("Select an audience of at most 1,000 active recipients.");
        return new Preview(digest(actor, draft, recipients), recipients);
    }

    @Transactional
    public int send(Confirmation request) {
        UUID actor = actor();
        Draft draft = request.draft();
        Preview resolved = preview(draft, actor);
        if (!resolved.fingerprint().equals(request.fingerprint())) throw new ConflictException("The audience or message changed. Preview it again.");
        if (resolved.recipients().isEmpty()) throw new ConflictException("Choose at least one active recipient.");
        UUID id = request.requestId();
        int count = resolved.recipients().size();
        int inserted = jdbc.update("""
                INSERT INTO notification_dispatches(id,sender_id,title,message,priority,recipient_count)
                VALUES(:id,:sender,:title,:message,:priority,:count)
                ON CONFLICT(id) DO NOTHING
                """, Map.of("id", id, "sender", actor, "title", draft.title().strip(), "message", draft.message().strip(),
                "priority", draft.priority().name(), "count", count));
        if (inserted == 0) throw new ConflictException("This confirmation has already been processed. Check delivery history.");
        jdbc.update("""
                INSERT INTO notifications(id,user_id,type,title,message,priority,dispatch_id)
                SELECT gen_random_uuid(), u.id, 'ANNOUNCEMENT', :title, :message, :priority, :id
                FROM users u WHERE u.id IN (:recipients) AND u.is_active AND NOT u.activation_pending
                """, Map.of("id", id, "title", draft.title().strip(), "message", draft.message().strip(),
                "priority", draft.priority().name(), "recipients", resolved.recipients().stream().map(Recipient::id).toList()));
        Integer delivered = jdbc.queryForObject("SELECT count(*) FROM notifications WHERE dispatch_id = :id",
                Map.of("id", id), Integer.class);
        if (!Objects.equals(count, delivered)) throw new ConflictException("Recipient eligibility changed. Preview again.");
        audit.record(actor, "NOTIFICATION_SENT", "NOTIFICATION_DISPATCH", id.toString(), "In-app notification sent to " + count + " recipients");
        return count;
    }

    @Transactional(readOnly = true)
    public List<Dispatch> history() {
        return jdbc.query("""
                SELECT d.*, u.full_name AS sender FROM notification_dispatches d JOIN users u ON u.id = d.sender_id
                ORDER BY d.created_at DESC, d.id DESC LIMIT 100
                """, (rs, index) -> new Dispatch(rs.getObject("id", UUID.class), rs.getString("sender"),
                rs.getString("title"), rs.getString("message"), rs.getString("priority"), rs.getInt("recipient_count"),
                rs.getObject("created_at", OffsetDateTime.class)));
    }

    @Transactional(readOnly = true)
    public List<Recipient> deliveries(UUID id) {
        return jdbc.query("""
                SELECT u.id, u.full_name FROM notifications n JOIN users u ON u.id = n.user_id
                WHERE n.dispatch_id = :id ORDER BY u.full_name, u.id
                """, Map.of("id", id), (rs, index) -> new Recipient(rs.getObject("id", UUID.class), rs.getString("full_name")));
    }

    private UUID actor() {
        return currentUser.currentUserId().orElseThrow();
    }

    private static <T> List<T> orDefault(List<T> values, T fallback) {
        return values == null || values.isEmpty() ? List.of(fallback) : values;
    }

    private static String digest(UUID actor, Draft draft, List<Recipient> recipients) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : List.of(actor.toString(), draft.priority().name(), draft.title().strip(), draft.message().strip())) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array());
                digest.update(bytes);
            }
            for (Recipient recipient : recipients) digest.update(recipient.id().toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
