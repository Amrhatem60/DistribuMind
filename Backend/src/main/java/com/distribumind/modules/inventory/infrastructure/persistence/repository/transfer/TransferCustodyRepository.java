package com.distribumind.modules.inventory.infrastructure.persistence.repository.transfer;

import static com.distribumind.modules.inventory.presentation.dto.transfer.StockTransferDtos.*;

import com.distribumind.shared.exception.ConflictException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TransferCustodyRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public TransferCustodyRepository(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public List<Custody> balances(UUID transfer) {
        return jdbc.query("""
                SELECT c.* FROM transfer_custody c JOIN stock_transfer_items i ON i.id=c.line_id
                WHERE i.transfer_id=? ORDER BY i.product_id,i.id
                """, TransferCustodyRepository::balance, transfer);
    }

    public Custody balance(UUID line) {
        return jdbc.query("""
                SELECT * FROM transfer_custody WHERE line_id=?
                """, TransferCustodyRepository::balance, line).stream().findFirst()
                .orElseThrow(() -> new ConflictException("Transfer line has no supported reservation or custody"));
    }

    private static Custody balance(ResultSet row, int index) throws SQLException {
        return new Custody(row.getObject("line_id", UUID.class), row.getInt("revision"), row.getBigDecimal("reserved_quantity"),
                row.getObject("dispatch_operation_id", UUID.class), row.getBigDecimal("shipped_quantity"),
                row.getBigDecimal("shipped_value"), row.getBigDecimal("remaining_quantity"), row.getBigDecimal("remaining_value"));
    }

    public void reserve(UUID line, int revision, BigDecimal quantity) {
        requireOne(jdbc.update("""
                INSERT INTO transfer_custody(line_id,revision,reserved_quantity) VALUES (?,?,?)
                ON CONFLICT (line_id) DO UPDATE SET revision=excluded.revision,reserved_quantity=excluded.reserved_quantity
                WHERE transfer_custody.reserved_quantity=0 AND transfer_custody.dispatch_operation_id IS NULL
                """, line, revision, quantity));
    }

    public void releaseReservation(UUID line, int revision, BigDecimal quantity) {
        requireOne(jdbc.update("""
                UPDATE transfer_custody SET reserved_quantity=0
                WHERE line_id=? AND revision=? AND reserved_quantity=? AND dispatch_operation_id IS NULL
                """, line, revision, quantity));
    }

    public void ship(UUID line, int revision, UUID operation, BigDecimal quantity, BigDecimal value) {
        requireOne(jdbc.update("""
                UPDATE transfer_custody SET dispatch_operation_id=?,shipped_quantity=?,shipped_value=?,
                    remaining_quantity=?,remaining_value=?,reserved_quantity=0
                WHERE line_id=? AND revision=? AND reserved_quantity=? AND dispatch_operation_id IS NULL
                """, operation, quantity, value, quantity, value, line, revision, quantity));
    }

    public void consume(UUID line, BigDecimal quantity, BigDecimal value) {
        requireOne(jdbc.update("""
                UPDATE transfer_custody SET remaining_quantity=remaining_quantity-?,remaining_value=remaining_value-?
                WHERE line_id=? AND remaining_quantity>=? AND remaining_value>=?
                """, quantity, value, line, quantity, value));
    }

    public boolean replay(UUID transfer, Action action, Command command) {
        return jdbc.query("""
                SELECT transfer_id=? AND kind=? AND payload=CAST(? AS jsonb) AS matches FROM transfer_events WHERE id=?
                """, (row, index) -> {
            if (!row.getBoolean("matches")) {
                throw new ConflictException("Transfer command identity already belongs to different evidence");
            }
            return true;
        }, transfer, action.name(), encode(command), command.commandId()).stream().findFirst().orElse(false);
    }

    public void event(UUID transfer, UUID actor, Action action, Command command) {
        requireOne(jdbc.update("""
                INSERT INTO transfer_events(id,transfer_id,revision,kind,actor_id,case_id,payload)
                VALUES (?,?,?,?,?,?,CAST(? AS jsonb)) ON CONFLICT DO NOTHING
                """, command.commandId(), transfer, command.revision(), action.name(), actor, command.caseId(), encode(command)));
    }

    public void eventLine(UUID event, UUID line, BigDecimal quantity, BigDecimal value, UUID operation) {
        jdbc.update("""
                INSERT INTO transfer_event_lines(event_id,line_id,quantity,value,operation_id) VALUES (?,?,?,?,?)
                """, event, line, quantity, value, operation);
    }

    public void discrepancy(UUID event, UUID line, DiscrepancyKind kind, BigDecimal quantity, BigDecimal value,
                            String location, String evidence) {
        jdbc.update("""
                INSERT INTO transfer_discrepancies(id,event_id,line_id,kind,quantity,value,location,evidence)
                VALUES (?,?,?,?,?,?,?,?)
                """, UUID.randomUUID(), event, line, kind.name(), quantity, value, location, evidence);
    }

    public List<Discrepancy> discrepancies(UUID transfer) {
        return jdbc.query("""
                SELECT d.*,EXISTS(SELECT FROM transfer_events r WHERE r.case_id=d.id AND r.kind='RESOLVE') AS resolved
                FROM transfer_discrepancies d JOIN stock_transfer_items i ON i.id=d.line_id
                WHERE i.transfer_id=? ORDER BY d.id
                """, (r, n) -> new Discrepancy(r.getObject("id", UUID.class), r.getObject("line_id", UUID.class),
                DiscrepancyKind.valueOf(r.getString("kind")), r.getBigDecimal("quantity"), r.getBigDecimal("value"),
                r.getString("location"), r.getString("evidence"), r.getBoolean("resolved"), List.of()), transfer);
    }

    public List<Event> events(UUID transfer) {
        return jdbc.query("""
                SELECT * FROM transfer_events WHERE transfer_id=? ORDER BY recorded_at,id
                """, (row, n) -> {
            UUID id = row.getObject("id", UUID.class);
            return new Event(id, Action.valueOf(row.getString("kind")), row.getObject("actor_id", UUID.class),
                    row.getObject("case_id", UUID.class), row.getTimestamp("recorded_at").toInstant(),
                    decode(row.getString("payload")), eventLines(id));
        }, transfer);
    }

    private List<EventLine> eventLines(UUID event) {
        return jdbc.query("""
                SELECT * FROM transfer_event_lines WHERE event_id=? ORDER BY line_id
                """, (r, n) -> new EventLine(r.getObject("line_id", UUID.class), r.getBigDecimal("quantity"),
                r.getBigDecimal("value"), r.getObject("operation_id", UUID.class)), event);
    }

    public List<UUID> financeTransfers(UUID actor) {
        return jdbc.queryForList("""
                SELECT DISTINCT transfer_id FROM transfer_events
                WHERE kind='PROPOSE' AND payload->>'disposition'='LOSS' AND payload->>'financeReviewerId'=CAST(? AS text)
                """, UUID.class, actor);
    }

    public List<FinanceReviewer> financeReviewers(UUID requester) {
        return jdbc.query("""
                SELECT DISTINCT u.id,u.full_name FROM users u JOIN user_roles ur ON ur.user_id=u.id
                JOIN roles r ON r.id=ur.role_id WHERE u.is_active AND r.name IN ('FINANCE','SUPER_ADMIN') AND u.id<>?
                ORDER BY u.full_name,u.id
                """, (r, n) -> new FinanceReviewer(r.getObject(1, UUID.class), r.getString(2)), requester);
    }

    public boolean activeRole(UUID account, String role) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
                    WHERE u.id=? AND u.is_active AND (r.name=? OR r.name='SUPER_ADMIN') FOR SHARE OF u)
                """, Boolean.class, account, role));
    }

    public boolean liveApproval(UUID review, UUID source, UUID reviewer, Object material) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT FROM operation_reviews v
                    JOIN warehouse_assignments origin ON origin.id=v.assignment_id AND origin.user_id=v.requester
                    JOIN warehouse_assignments signer ON signer.user_id=v.approved_by AND signer.warehouse_id=?
                    WHERE v.record_id=? AND v.operation='TRANSFER_RELEASE' AND v.approved_by=? AND v.payload=CAST(? AS jsonb)
                    AND origin.ends_at IS NULL AND origin.starts_at<=clock_timestamp()
                    AND EXISTS (SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
                        WHERE u.id=v.requester AND u.is_active AND r.name=v.requester_role
                          AND ((origin.kind='SUPER_ADMIN_ACCESS' AND v.requester_role='SUPER_ADMIN')
                            OR (origin.kind IN ('MEMBER','PRIMARY_MANAGER') AND v.requester_role='WAREHOUSE')))
                    AND signer.ends_at IS NULL AND signer.starts_at<=clock_timestamp() AND ((signer.kind='PRIMARY_MANAGER' AND EXISTS (SELECT 1 FROM current_warehouse_assignments current_assignment WHERE current_assignment.user_id=signer.user_id AND current_assignment.warehouse_id=signer.warehouse_id AND current_assignment.kind='PRIMARY_MANAGER')) OR (signer.kind='SUPER_ADMIN_ACCESS' AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id JOIN users u ON u.id=ur.user_id WHERE u.id=signer.user_id AND u.is_active AND r.name='SUPER_ADMIN')))
                    FOR SHARE OF origin,signer)
                """, Boolean.class, source, review, reviewer, encode(material)));
    }

    public boolean approvalEligible(UUID review, UUID source) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT FROM operation_reviews v
                    JOIN warehouse_assignments origin ON origin.id=v.assignment_id AND origin.user_id=v.requester
                    JOIN warehouse_assignments signer ON signer.user_id=v.approved_by AND signer.warehouse_id=? AND signer.ends_at IS NULL AND signer.starts_at<=clock_timestamp()
                    WHERE v.record_id=? AND v.operation='TRANSFER_RELEASE' AND ((signer.kind='PRIMARY_MANAGER' AND EXISTS (SELECT 1 FROM current_warehouse_assignments current_assignment WHERE current_assignment.user_id=signer.user_id AND current_assignment.warehouse_id=signer.warehouse_id AND current_assignment.kind='PRIMARY_MANAGER')) OR (signer.kind='SUPER_ADMIN_ACCESS' AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id JOIN users u ON u.id=ur.user_id WHERE u.id=signer.user_id AND u.is_active AND r.name='SUPER_ADMIN')))
                        AND origin.ends_at IS NULL AND origin.starts_at<=clock_timestamp()
                    AND EXISTS (SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
                        WHERE u.id=v.requester AND u.is_active AND r.name=v.requester_role
                          AND ((origin.kind='SUPER_ADMIN_ACCESS' AND v.requester_role='SUPER_ADMIN')
                            OR (origin.kind IN ('MEMBER','PRIMARY_MANAGER') AND v.requester_role='WAREHOUSE'))))
                """, Boolean.class, source, review));
    }

    public boolean reconciled(UUID transfer) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT transfer_custody_reconciles(?)", Boolean.class, transfer));
    }

    public boolean legacyDispatchValueSupported(UUID transfer) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT FROM stock_transfer_items WHERE transfer_id=?)
                    AND NOT EXISTS (
                        SELECT FROM stock_transfer_items i JOIN stock_transfers t ON t.id=i.transfer_id
                        LEFT JOIN LATERAL (
                            SELECT count(*) total,count(*) FILTER (WHERE o.source_line_id=i.id AND o.source_id=t.id
                                AND m.warehouse_id=t.source_warehouse_id AND -m.quantity_delta=i.quantity
                                AND -o.quantity_delta=i.quantity AND o.carrying_value_delta IS NOT NULL
                                AND o.carrying_value_delta<=0) supported
                            FROM stock_movements m LEFT JOIN inventory_operations o ON o.id=m.operation_id
                            WHERE m.reference_type='STOCK_TRANSFER' AND m.reference_id=t.id
                                AND m.product_id=i.product_id AND m.movement_type='TRANSFER_OUT'
                        ) posted ON true
                        WHERE i.transfer_id=? AND (posted.total<>1 OR posted.supported<>1))
                """, Boolean.class, transfer, transfer));
    }

    private String encode(Object evidence) {
        try { return json.writeValueAsString(evidence); }
        catch (JsonProcessingException e) { throw new IllegalArgumentException("Transfer evidence cannot be serialized", e); }
    }

    private Command decode(String payload) {
        try { return json.readValue(payload, Command.class); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Stored transfer evidence cannot be read", e); }
    }

    private void requireOne(int changed) {
        if (changed != 1) throw new ConflictException("Transfer command or custody changed concurrently");
    }
}
