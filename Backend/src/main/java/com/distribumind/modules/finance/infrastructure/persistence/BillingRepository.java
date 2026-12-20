package com.distribumind.modules.finance.infrastructure.persistence;

import static com.distribumind.modules.finance.presentation.dto.BillingDtos.*;

import com.distribumind.modules.finance.api.ReturnBilling.InvoiceReference;
import com.distribumind.modules.finance.api.PrepaidFunds;
import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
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
public class BillingRepository implements PrepaidFunds {
    private static final String AVAILABLE_PAYMENT = """
            SELECT p.id,p.payment_number,p.amount
                - COALESCE((SELECT SUM(allocated_amount) FROM sales_ar_payment_totals WHERE payment_id=p.id),0)
                - COALESCE((SELECT SUM(GREATEST(LEAST(commitment.prepaid_amount,sale.total_amount-COALESCE(closed.cancelled_net,0))
                                - COALESCE((SELECT SUM(amount_delta) FROM sales_ar_settlements
                                            WHERE prepaid_order_id=commitment.sales_order_id),0),0))
                            FROM sales_commercial_commitments commitment
                            JOIN sales_orders sale ON sale.id=commitment.sales_order_id
                            LEFT JOIN sales_remainder_closures closed ON closed.sales_order_id=sale.id
                            WHERE commitment.payment_id=p.id AND sale.status <> 'CANCELLED'),0) AS available
            FROM payments p WHERE p.customer_id=? AND p.status='RECORDED'
            """;
    private static final String INVOICE_SELECT = """
            SELECT invoice.*,
                COALESCE((SELECT SUM(allocated_amount) FROM sales_ar_payment_totals allocation
                    JOIN payments payment ON payment.id = allocation.payment_id
                    WHERE allocation.invoice_id = invoice.id AND payment.status = 'RECORDED'), 0) AS allocated,
                COALESCE((SELECT SUM(applied) FROM sales_ar_credit_totals credit
                    WHERE credit.invoice_id = invoice.id), 0) AS credits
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
                  AND (EXISTS (SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id WHERE u.id=? AND u.is_active AND r.name='SUPER_ADMIN') OR NOT EXISTS (SELECT 1 FROM invoice_receiving_sites s WHERE s.invoice_id=i.id AND NOT EXISTS
                    (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=s.warehouse_id)))
                  AND i.sales_order_id IS NOT NULL AND EXISTS (SELECT 1 FROM invoice_items item
                      JOIN fulfilment_items issued ON issued.id=item.fulfilment_item_id
                      JOIN sales_shipments shipment ON shipment.id=issued.fulfilment_id AND shipment.status='DELIVERED'
                      WHERE item.invoice_id = i.id)
                ORDER BY i.issue_date DESC, i.created_at DESC, i.id LIMIT ? OFFSET ?
                """, (rs, row) -> new InvoiceReference(rs.getObject("id", UUID.class), rs.getString("invoice_number")),
                actor,actor,size, (long) page * size);
    }

    public Optional<String> printableSnapshot(UUID id) {
        return jdbc.query("SELECT snapshot::text FROM invoice_documents WHERE invoice_id = ?",
                (rs, index) -> rs.getString(1), id).stream().findFirst();
    }

    public void capturePrintableSnapshot(UUID id, String issuer, int terms) {
        jdbc.update("""
                INSERT INTO invoice_documents(invoice_id, snapshot)
                VALUES (?, invoice_document_snapshot(?, CAST(? AS jsonb), ?, false))
                """, id, id, issuer, terms);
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

    public UUID createCreditNote(String number, UUID invoiceId, UUID returnId, BigDecimal amount) {
        return jdbc.queryForObject("""
                INSERT INTO credit_notes(credit_note_number, invoice_id, return_id, amount, status)
                VALUES (?, ?, ?, ?, 'APPROVED') RETURNING id
                """, UUID.class, number, invoiceId, returnId, amount);
    }

    public void refreshSettlement(UUID id) {
        var settled = invoice(id, false).orElseThrow();
        String status = settled.outstanding().signum() == 0 ? "PAID"
                : settled.allocated().signum() > 0 || settled.approvedCredits().signum() > 0 ? "PARTIALLY_PAID" : "UNPAID";
        jdbc.update("UPDATE invoices SET amount_paid=?,status=?,version=version+1 WHERE id=?",
                settled.allocated(), status, id);
    }

    public long version(UUID invoice) {
        return jdbc.queryForObject("SELECT version FROM invoices WHERE id=?", Long.class, invoice);
    }

    public boolean hasReturnClaims(UUID invoice) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM returns WHERE invoice_id=? AND status<>'REJECTED')
                """, Boolean.class, invoice));
    }

    public record Prepayment(UUID paymentId, BigDecimal remaining) {}

    public Optional<Prepayment> prepaidForOrder(UUID order) {
        return jdbc.query("""
                SELECT commitment.payment_id,LEAST(commitment.prepaid_amount,sale.total_amount-COALESCE(closed.cancelled_net,0))
                      - COALESCE((SELECT SUM(amount_delta) FROM sales_ar_settlements WHERE prepaid_order_id=sale.id),0)
                FROM sales_commercial_commitments commitment JOIN sales_orders sale ON sale.id=commitment.sales_order_id
                JOIN payments payment ON payment.id=commitment.payment_id AND payment.status='RECORDED'
                LEFT JOIN sales_remainder_closures closed ON closed.sales_order_id=sale.id
                WHERE sale.id=? FOR UPDATE OF payment
                """, (rs, row) -> new Prepayment(rs.getObject(1, UUID.class), rs.getBigDecimal(2)), order).stream().findFirst();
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

    @Override
    public void requireAvailable(UUID payment, UUID customer, BigDecimal amount) {
        if (jdbc.queryForList("""
                SELECT id FROM payments WHERE id=? AND customer_id=? AND status='RECORDED' FOR UPDATE
                """, UUID.class, payment, customer).isEmpty()) {
            throw new ConflictException("An available payment from this customer is required");
        }
        var available = jdbc.query(AVAILABLE_PAYMENT + " AND p.id=?", this::availablePayment, customer, payment).get(0);
        if (available.available().compareTo(amount) < 0) {
            throw new ConflictException("The payment has insufficient uncommitted funds");
        }
    }

    @Override
    public List<AvailablePayment> availableFor(UUID customer) {
        return jdbc.query(AVAILABLE_PAYMENT + " ORDER BY p.payment_date,p.id", this::availablePayment, customer).stream()
                .filter(p -> p.available().signum() > 0).toList();
    }

    private AvailablePayment availablePayment(ResultSet row, int index) throws SQLException {
        return new AvailablePayment(row.getObject("id", UUID.class), row.getString("payment_number"), row.getBigDecimal("available"));
    }

    public List<PaymentHistoryEntry> paymentHistory(UUID invoiceId) {
        return jdbc.query("""
                SELECT p.id,p.payment_number,p.payment_date,SUM(a.allocated_amount) AS allocated_amount
                FROM sales_ar_payment_totals a JOIN payments p ON p.id=a.payment_id
                WHERE a.invoice_id=? AND p.status='RECORDED'
                GROUP BY p.id,p.payment_number,p.payment_date HAVING SUM(a.allocated_amount)>0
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
        UUID customer = rs.getObject("customer_id", UUID.class);
        BigDecimal amount = rs.getBigDecimal("amount");
        List<Allocation> totals = jdbc.query("""
                SELECT invoice_id,SUM(allocated_amount) AS allocated_amount FROM sales_ar_payment_totals
                WHERE payment_id=? GROUP BY invoice_id HAVING SUM(allocated_amount)>0 ORDER BY invoice_id
                """, (entry, index) -> new Allocation(entry.getObject(1, UUID.class), entry.getBigDecimal(2)), id);
        BigDecimal unallocated = amount.subtract(totals.stream().map(Allocation::amount).reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal available = jdbc.query(AVAILABLE_PAYMENT + " AND p.id=?", this::availablePayment, customer, id).stream()
                .map(AvailablePayment::available).findFirst().orElse(BigDecimal.ZERO);
        List<Settlement> entries = jdbc.query("""
                SELECT id,invoice_id,allocated_amount,prepaid_order_id FROM sales_ar_payment_totals entry WHERE payment_id=?
                    AND allocated_amount>0 AND NOT EXISTS(SELECT 1 FROM sales_ar_settlements reversed WHERE reversed.reverses=entry.id)
                ORDER BY invoice_id,id
                """, (entry, index) -> new Settlement(entry.getObject(1, UUID.class), entry.getObject(2, UUID.class), id,
                null, entry.getBigDecimal(3), entry.getObject(4, UUID.class)), id);
        return new Payment(id, rs.getString("payment_number"), rs.getObject("customer_id", UUID.class),
                rs.getObject("payment_date", LocalDate.class), amount, rs.getString("method"),
                rs.getString("reference"), rs.getString("status"), totals, unallocated, available, entries);
    }

    public List<Allocation> initialAllocations(UUID payment) {
        return jdbc.query("SELECT invoice_id,allocated_amount FROM payment_allocations WHERE payment_id=?",
                (allocation, index) -> new Allocation(allocation.getObject("invoice_id", UUID.class),
                allocation.getBigDecimal("allocated_amount")), payment);
    }
}
