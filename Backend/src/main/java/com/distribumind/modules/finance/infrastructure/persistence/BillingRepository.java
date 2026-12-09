package com.distribumind.modules.finance.infrastructure.persistence;

import static com.distribumind.modules.finance.presentation.dto.BillingDtos.*;

import com.distribumind.modules.finance.api.ReturnBilling.InvoiceReference;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BillingRepository {
    private static final String INVOICE_SELECT = """
            SELECT invoice.*,
                COALESCE((SELECT SUM(allocated_amount) FROM payment_allocations allocation
                    JOIN payments payment ON payment.id = allocation.payment_id
                    WHERE allocation.invoice_id = invoice.id AND payment.status = 'RECORDED'), 0) AS allocated,
                COALESCE((SELECT SUM(amount) FROM credit_notes credit
                    WHERE credit.invoice_id = invoice.id AND credit.status = 'APPROVED'), 0) AS credits
            FROM invoices invoice
            """;
    private static final RowMapper<Invoice> INVOICE = (rs, row) -> {
        BigDecimal total = rs.getBigDecimal("total_amount");
        BigDecimal allocated = rs.getBigDecimal("allocated");
        BigDecimal credits = rs.getBigDecimal("credits");
        String status = rs.getString("status");
        BigDecimal outstanding = List.of("DRAFT", "VOID").contains(status)
                ? BigDecimal.ZERO : total.subtract(allocated).subtract(credits).max(BigDecimal.ZERO);
        LocalDate due = rs.getObject("due_date", LocalDate.class);
        return new Invoice(rs.getObject("id", UUID.class), rs.getString("invoice_number"),
                rs.getObject("customer_id", UUID.class), rs.getObject("sales_order_id", UUID.class),
                rs.getObject("issue_date", LocalDate.class), due, total, allocated, credits, outstanding,
                status, outstanding.signum() > 0 && due.isBefore(LocalDate.now(ZoneId.of("Africa/Cairo"))));
    };
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public BillingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    public Optional<Invoice> invoice(UUID id, boolean lock) {
        // Acquire the row lock before reading allocations so a waiter observes the latest commit.
        if (lock && jdbc.query("SELECT id FROM invoices WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getObject(1, UUID.class), id).isEmpty()) return Optional.empty();
        return jdbc.query(INVOICE_SELECT + " WHERE invoice.id = ?", INVOICE, id).stream().findFirst();
    }

    public List<Invoice> invoices(List<UUID> customers, int page, int size) {
        if (customers != null && customers.isEmpty()) return List.of();
        String tail = " ORDER BY invoice.created_at DESC, invoice.id LIMIT :size OFFSET :offset";
        if (customers == null) return named.query(INVOICE_SELECT + tail,
                Map.of("size", size, "offset", (long) page * size), INVOICE);
        return named.query(INVOICE_SELECT + " WHERE invoice.customer_id IN (:customers)" + tail,
                Map.of("customers", customers, "size", size, "offset", (long) page * size), INVOICE);
    }

    public List<Invoice> openInvoices(UUID customerId) {
        return jdbc.query(INVOICE_SELECT + """
                WHERE invoice.customer_id = ? AND invoice.status IN ('UNPAID', 'PARTIALLY_PAID', 'ISSUED', 'OVERDUE')
                ORDER BY invoice.due_date, invoice.id
                """, INVOICE, customerId).stream().filter(invoice -> invoice.outstanding().signum() > 0).toList();
    }

    public List<InvoiceReference> issuedSales(UUID actor,int page, int size) {
        return jdbc.query("""
                SELECT i.id, i.invoice_number FROM invoices i
                WHERE i.status IN ('ISSUED', 'UNPAID', 'PARTIALLY_PAID', 'PAID', 'OVERDUE')
                  AND NOT EXISTS (SELECT 1 FROM invoice_receiving_sites s WHERE s.invoice_id=i.id AND NOT EXISTS
                    (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=s.warehouse_id))
                  AND i.sales_order_id IS NOT NULL AND EXISTS (SELECT 1 FROM invoice_items item
                      WHERE item.invoice_id = i.id AND item.fulfilment_item_id IS NOT NULL)
                ORDER BY i.issue_date DESC, i.created_at DESC, i.id LIMIT ? OFFSET ?
                """, (rs, row) -> new InvoiceReference(rs.getObject("id", UUID.class), rs.getString("invoice_number")),
                actor,size, (long) page * size);
    }

    public List<InvoiceLine> invoiceLines(UUID id) {
        return jdbc.query("""
                SELECT fulfilment_item_id, product_id, quantity, unit_price, discount_amount, line_total
                FROM invoice_items WHERE invoice_id = ? ORDER BY id
                """, (rs, row) -> new InvoiceLine(rs.getObject("fulfilment_item_id", UUID.class),
                rs.getObject("product_id", UUID.class), rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_price"),
                rs.getBigDecimal("discount_amount"), rs.getBigDecimal("line_total")), id);
    }

    public boolean fulfilmentAlreadyBilled(UUID fulfilmentItemId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM invoice_items item JOIN invoices invoice ON invoice.id = item.invoice_id
                    WHERE item.fulfilment_item_id = ? AND invoice.status <> 'VOID'
                )
                """, Boolean.class, fulfilmentItemId));
    }

    public void createInvoice(UUID id, String number, UUID customer, UUID order, LocalDate date,
                              LocalDate due, BigDecimal total, List<InvoiceLine> items) {
        jdbc.update("""
                INSERT INTO invoices(id, invoice_number, customer_id, sales_order_id, issue_date, due_date, total_amount)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, number, customer, order, date, due, total);
        for (InvoiceLine item : items) {
            jdbc.update("""
                    INSERT INTO invoice_items(invoice_id, fulfilment_item_id, product_id, quantity, unit_price,
                        discount_amount, line_total)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, id, item.fulfilmentItemId(), item.productId(), item.quantity(), item.unitPrice(),
                    item.discount(), item.total());
        }
    }

    public void issue(UUID id, LocalDate issue, LocalDate due, String status) {
        jdbc.update("""
                UPDATE invoices SET issue_date = ?, due_date = ?, status = ?, version = version + 1 WHERE id = ?
                """, issue, due, status, id);
    }

    public void voidInvoice(UUID id) {
        jdbc.update("UPDATE invoices SET status = 'VOID', version = version + 1 WHERE id = ?", id);
    }

    public void createCreditNote(String number, UUID invoiceId, UUID returnId, BigDecimal amount) {
        jdbc.update("""
                INSERT INTO credit_notes(credit_note_number, invoice_id, return_id, amount, status)
                VALUES (?, ?, ?, ?, 'APPROVED')
                """, number, invoiceId, returnId, amount);
    }

    public void updateCreditStatus(UUID id, String status) {
        jdbc.update("UPDATE invoices SET status = ?, version = version + 1 WHERE id = ?", status, id);
    }

    public void createPayment(UUID id, String number, PaymentRequest request) {
        jdbc.update("""
                INSERT INTO payments(id, payment_number, customer_id, payment_date, amount, method, reference)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, number, request.customerId(), request.paymentDate(), request.amount(), request.method().name(),
                request.reference() == null ? null : request.reference().strip());
    }

    public void recordAllocation(UUID paymentId, Invoice invoice, BigDecimal amount) {
        jdbc.update("""
                INSERT INTO payment_allocations(payment_id, invoice_id, allocated_amount) VALUES (?, ?, ?)
                """, paymentId, invoice.id(), amount);
        jdbc.update("""
                UPDATE invoices SET amount_paid = ?, status = ?, version = version + 1 WHERE id = ?
                """, invoice.allocated().add(amount), amount.compareTo(invoice.outstanding()) == 0
                ? "PAID" : "PARTIALLY_PAID", invoice.id());
    }

    public Optional<Payment> payment(UUID id) {
        return jdbc.query("SELECT * FROM payments WHERE id = ?", this::paymentRow, id).stream().findFirst();
    }

    public List<PaymentHistoryEntry> paymentHistory(UUID invoiceId) {
        return jdbc.query("""
                SELECT p.id,p.payment_number,p.payment_date,a.allocated_amount
                FROM payment_allocations a JOIN payments p ON p.id=a.payment_id
                WHERE a.invoice_id=? AND p.status='RECORDED'
                ORDER BY p.payment_date DESC,p.id LIMIT 100
                """, (rs, row) -> new PaymentHistoryEntry(rs.getObject("id", UUID.class),rs.getString("payment_number"),
                rs.getObject("payment_date", LocalDate.class),rs.getBigDecimal("allocated_amount")), invoiceId);
    }

    public List<Payment> payments(int page, int size) {
        return jdbc.query("""
                SELECT * FROM payments ORDER BY created_at DESC, id LIMIT ? OFFSET ?
                """, this::paymentRow, size, (long) page * size);
    }

    private Payment paymentRow(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        UUID id = rs.getObject("id", UUID.class);
        return new Payment(id, rs.getString("payment_number"), rs.getObject("customer_id", UUID.class),
                rs.getObject("payment_date", LocalDate.class), rs.getBigDecimal("amount"), rs.getString("method"),
                rs.getString("reference"), rs.getString("status"), jdbc.query("""
                        SELECT invoice_id, allocated_amount FROM payment_allocations WHERE payment_id = ? ORDER BY invoice_id
                        """, (allocation, index) -> new Allocation(allocation.getObject("invoice_id", UUID.class),
                        allocation.getBigDecimal("allocated_amount")), id));
    }
}
