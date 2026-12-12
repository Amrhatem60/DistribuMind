package com.distribumind.modules.finance.infrastructure.persistence;

import static com.distribumind.modules.finance.presentation.dto.BillingDtos.*;

import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SettlementRepository {
    private final JdbcTemplate jdbc;

    public SettlementRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Settlement> find(UUID id) {
        return jdbc.query("""
                SELECT id,invoice_id,payment_id,credit_note_id,amount_delta AS amount,prepaid_order_id
                FROM sales_ar_settlements WHERE id=?
                """, (row, index) -> settlement(row), id).stream().findFirst();
    }

    public Optional<Settlement> reversible(UUID id, UUID invoice) {
        return jdbc.query("""
                SELECT allocation.id,invoice_id,payment_id,NULL::uuid AS credit_note_id,allocated_amount AS amount,prepaid_order_id
                FROM sales_ar_payment_totals allocation
                WHERE id=? AND invoice_id=? AND allocated_amount>0 AND prepaid_order_id IS NULL
                    AND NOT EXISTS(SELECT 1 FROM sales_ar_settlements reversed WHERE reversed.reverses=allocation.id)
                """, (row, index) -> settlement(row), id, invoice).stream().findFirst();
    }

    private Settlement settlement(ResultSet row) throws SQLException {
        return new Settlement(row.getObject("id", UUID.class), row.getObject("invoice_id", UUID.class),
                row.getObject("payment_id", UUID.class), row.getObject("credit_note_id", UUID.class),
                row.getBigDecimal("amount"), row.getObject("prepaid_order_id", UUID.class));
    }

    public Settlement post(UUID id, UUID invoice, UUID payment, UUID credit, BigDecimal amount, UUID actor,
                           UUID reverses, UUID prepaidOrder) {
        try {
            jdbc.update("""
                    INSERT INTO sales_ar_settlements(id,invoice_id,payment_id,credit_note_id,amount_delta,posted_by,reverses,prepaid_order_id)
                    VALUES (?,?,?,?,?,?,?,?)
                    """, id, invoice, payment, credit, amount, actor, reverses, prepaidOrder);
        } catch (DuplicateKeyException duplicate) {
            throw new ConflictException("This settlement key or allocation reversal has already been used");
        }
        return new Settlement(id, invoice, payment, credit, amount, prepaidOrder);
    }

    public void manageCredit(UUID id) {
        jdbc.update("INSERT INTO sales_customer_credits(credit_note_id) VALUES (?)", id);
    }

    private static final String CREDIT_BALANCES = """
            SELECT note.id,note.credit_note_number,invoice.customer_id,note.amount,
                   note.amount-COALESCE((SELECT SUM(applied) FROM sales_ar_credit_totals WHERE credit_note_id=note.id),0) AS remaining
            FROM sales_customer_credits managed JOIN credit_notes note ON note.id=managed.credit_note_id
            JOIN invoices invoice ON invoice.id=note.invoice_id
            """;

    public List<CustomerCredit> credits(UUID customer) {
        return jdbc.query(CREDIT_BALANCES + " WHERE invoice.customer_id=? ORDER BY note.created_at,note.id",
                this::customerCredit, customer);
    }

    public Optional<CustomerCredit> credit(UUID id) {
        return jdbc.query(CREDIT_BALANCES + " WHERE note.id=?", this::customerCredit, id).stream().findFirst();
    }

    private CustomerCredit customerCredit(ResultSet row, int index) throws SQLException {
        return new CustomerCredit(row.getObject(1, UUID.class), row.getString(2), row.getObject(3, UUID.class),
                row.getBigDecimal(4), row.getBigDecimal(5));
    }

    public Optional<Correction> correction(UUID id) {
        return jdbc.query("SELECT * FROM sales_ar_corrections WHERE id=?", this::mapCorrection, id).stream().findFirst();
    }

    public List<Correction> corrections(UUID invoice) {
        return jdbc.query("SELECT * FROM sales_ar_corrections WHERE invoice_id=? ORDER BY applied_at NULLS FIRST,id",
                this::mapCorrection, invoice);
    }

    private Correction mapCorrection(ResultSet row, int index) throws SQLException {
        return new Correction(row.getObject("id", UUID.class), row.getObject("customer_id", UUID.class),
                row.getObject("invoice_id", UUID.class), row.getObject("payment_allocation_id", UUID.class),
                row.getLong("observed_version"), row.getString("reason"), row.getTimestamp("applied_at") != null);
    }

    public void propose(Correction correction) {
        jdbc.update("""
                INSERT INTO sales_ar_corrections(id,customer_id,invoice_id,payment_allocation_id,observed_version,reason)
                VALUES (?,?,?,?,?,?)
                """, correction.id(), correction.customerId(), correction.invoiceId(), correction.paymentAllocationId(),
                correction.observedVersion(), correction.reason());
    }

    public void markCorrected(UUID id) {
        jdbc.update("UPDATE sales_ar_corrections SET applied_at=clock_timestamp() WHERE id=? AND applied_at IS NULL", id);
    }
}
