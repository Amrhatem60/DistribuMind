package com.distribumind.modules.finance.infrastructure.persistence;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ReceivablesRepository {
    private final JdbcTemplate jdbc;

    public ReceivablesRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Receivable> issuedForCustomer(UUID customerId) {
        return jdbc.query("""
                SELECT invoice.sales_order_id, invoice.total_amount,
                       GREATEST(invoice.total_amount
                           - COALESCE(payment.allocated, 0)
                           - COALESCE(credit.approved, 0), 0) AS outstanding
                FROM invoices invoice
                LEFT JOIN LATERAL (
                    SELECT SUM(allocation.allocated_amount) AS allocated
                    FROM payment_allocations allocation
                    JOIN payments payment ON payment.id = allocation.payment_id
                    WHERE allocation.invoice_id = invoice.id AND payment.status = 'RECORDED'
                ) payment ON TRUE
                LEFT JOIN LATERAL (
                    SELECT SUM(amount) AS approved FROM credit_notes
                    WHERE invoice_id = invoice.id AND status = 'APPROVED'
                ) credit ON TRUE
                WHERE invoice.customer_id = ?
                  AND invoice.status IN ('ISSUED', 'UNPAID', 'PARTIALLY_PAID', 'PAID', 'OVERDUE')
                """, (rs, row) -> new Receivable(rs.getObject("sales_order_id", UUID.class),
                rs.getBigDecimal("total_amount"), rs.getBigDecimal("outstanding")), customerId);
    }

    public record Receivable(UUID orderId, BigDecimal total, BigDecimal outstanding) {}
}
