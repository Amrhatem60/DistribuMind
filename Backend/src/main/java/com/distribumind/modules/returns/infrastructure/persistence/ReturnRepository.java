package com.distribumind.modules.returns.infrastructure.persistence;

import static com.distribumind.modules.returns.presentation.dto.ReturnDtos.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ReturnRepository {
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public ReturnRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    private RowMapper<ReturnRecord> mapper() {
        return (rs, row) -> {
            UUID id = rs.getObject("id", UUID.class);
            return new ReturnRecord(id, rs.getString("return_number"), rs.getObject("customer_id", UUID.class),
                    rs.getObject("sales_order_id", UUID.class), rs.getObject("invoice_id", UUID.class),
                    rs.getString("status"), rs.getString("reason"), rs.getTimestamp("created_at").toInstant(), items(id));
        };
    }

    public Optional<ReturnRecord> find(UUID id, boolean lock) {
        return jdbc.query("SELECT * FROM returns WHERE id = ?" + (lock ? " FOR UPDATE" : ""), mapper(), id)
                .stream().findFirst();
    }

    public List<ReturnRecord> list(List<UUID> customers) {
        if (customers == null) return jdbc.query("SELECT * FROM returns ORDER BY created_at DESC, id", mapper());
        if (customers.isEmpty()) return List.of();
        return named.query("SELECT * FROM returns WHERE customer_id IN (:customers) ORDER BY created_at DESC, id",
                Map.of("customers", customers), mapper());
    }

    public List<UUID> invoiceSites(UUID invoice) {
        return jdbc.queryForList("SELECT warehouse_id FROM invoice_receiving_sites WHERE invoice_id=? ORDER BY warehouse_id",UUID.class,invoice);
    }

    public List<UUID> returnSites(UUID id) {
        return jdbc.queryForList("SELECT warehouse_id FROM return_warehouse_sites WHERE return_id=? ORDER BY warehouse_id",UUID.class,id);
    }

    public UUID requester(UUID id) {
        return jdbc.queryForObject("SELECT requested_by FROM returns WHERE id=?",UUID.class,id);
    }

    public UUID inspector(UUID id) {
        return jdbc.queryForObject("SELECT inspected_by FROM returns WHERE id=?", UUID.class, id);
    }

    public void recordInspector(UUID id, UUID actor) {
        jdbc.update("UPDATE returns SET inspected_by=? WHERE id=?", actor, id);
    }

    public void custody(ReturnLine line, UUID warehouse, BigDecimal originalValue, UUID receiver) {
        jdbc.update("""
                INSERT INTO sales_return_custody(return_item_id,warehouse_id,disposition,quantity,original_value,received_by)
                VALUES (?,?,?,?,?,?)
                """, line.id(), warehouse, line.disposition(), line.quantity(), originalValue, receiver);
    }

    public List<ReturnRecord> visible(UUID actor,boolean enterprise,boolean sales,boolean warehouse) {
        return jdbc.query("""
                SELECT r.* FROM returns r JOIN customers c ON c.id=r.customer_id
                WHERE ? OR (? AND c.sales_rep_id=?) OR (? AND EXISTS
                  (SELECT 1 FROM return_warehouse_sites s WHERE s.return_id=r.id)
                  AND NOT EXISTS (SELECT 1 FROM return_warehouse_sites s WHERE s.return_id=r.id
                    AND NOT EXISTS (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=s.warehouse_id)))
                ORDER BY r.created_at DESC,r.id
                """,mapper(),enterprise,sales,actor,warehouse,actor);
    }

    public void create(UUID id, String number, UUID customer, UUID order, UUID invoice, String reason,UUID requester) {
        jdbc.update("""
                INSERT INTO returns(id, return_number, customer_id, sales_order_id, invoice_id, reason, requested_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, number, customer, order, invoice, reason,requester);
    }

    public void addItem(UUID id, UUID source, UUID product, UUID orderItem, BigDecimal quantity) {
        jdbc.update("""
                INSERT INTO return_items(return_id, fulfilment_item_id, product_id, sales_order_item_id, quantity, disposition)
                VALUES (?, ?, ?, ?, ?, 'PENDING')
                """, id, source, product, orderItem, quantity);
    }

    public void inspect(UUID id, InspectionLine request) {
        jdbc.update("UPDATE return_items SET disposition = ?, restock_warehouse_id = ?, reason = ? WHERE id = ?",
                request.disposition().name(), request.warehouseId(), request.notes(), id);
    }

    public BigDecimal used(UUID invoice, UUID fulfilmentItem, boolean approvedOnly) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(item.quantity), 0) FROM return_items item JOIN returns ret ON ret.id = item.return_id
                WHERE ret.invoice_id = ? AND item.fulfilment_item_id = ? AND item.disposition <> 'REJECTED'
                  AND ret.status <> 'REJECTED' AND (NOT ? OR ret.status IN ('APPROVED', 'CREDITED')
                        OR (ret.status='RECEIVED' AND NOT EXISTS (
                            SELECT 1 FROM sales_return_custody custody WHERE custody.return_item_id=item.id)))
                """, BigDecimal.class, invoice, fulfilmentItem, approvedOnly);
    }

    public BigDecimal receivedQuantity(UUID fulfilmentItem) {
        return jdbc.queryForObject("""
                SELECT coalesce(sum(i.quantity),0) FROM return_items i JOIN returns r ON r.id=i.return_id
                WHERE i.fulfilment_item_id=? AND r.status IN ('RECEIVED','CREDITED') AND i.disposition<>'REJECTED'
                """, BigDecimal.class, fulfilmentItem);
    }

    public void status(UUID id, String status) {
        jdbc.update("UPDATE returns SET status = ? WHERE id = ?", status, id);
    }

    private List<ReturnLine> items(UUID id) {
        return jdbc.query("""
                SELECT * FROM return_items WHERE return_id = ? ORDER BY product_id, id
                """, (rs, row) -> new ReturnLine(rs.getObject("id", UUID.class),
                rs.getObject("fulfilment_item_id", UUID.class), rs.getObject("product_id", UUID.class),
                rs.getObject("sales_order_item_id", UUID.class), rs.getBigDecimal("quantity"), rs.getString("disposition"),
                rs.getObject("restock_warehouse_id", UUID.class), rs.getString("reason")), id);
    }
}
