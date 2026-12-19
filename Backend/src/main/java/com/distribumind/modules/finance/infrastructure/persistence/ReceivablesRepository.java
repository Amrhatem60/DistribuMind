package com.distribumind.modules.finance.infrastructure.persistence;

import java.math.BigDecimal;
import java.time.LocalDate;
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
        return jdbc.query(OUTSTANDING + " WHERE invoice.customer_id = ? AND " + ACTIVE,
                (rs, row) -> new Receivable(rs.getObject("sales_order_id", UUID.class),
                rs.getBigDecimal("total_amount"), rs.getBigDecimal("outstanding")), customerId);
    }

    public List<OpenInvoice> openForReport(UUID warehouse, UUID customer) {
        return jdbc.query("SELECT * FROM (" + OUTSTANDING + """
                WHERE (CAST(? AS uuid) IS NULL OR sale.warehouse_id = ?)
                  AND (CAST(? AS uuid) IS NULL OR invoice.customer_id = ?) AND
                """ + ACTIVE + """
                ) report WHERE outstanding > 0 ORDER BY due_date, id
                """, (rs, row) -> new OpenInvoice(rs.getObject("id", UUID.class),
                rs.getString("invoice_number"), rs.getObject("customer_id", UUID.class), rs.getString("customer_name"),
                rs.getObject("warehouse_id", UUID.class), rs.getString("warehouse_name"),
                rs.getObject("due_date", LocalDate.class), rs.getBigDecimal("outstanding")),
                warehouse, warehouse, customer, customer);
    }

    private static final String ACTIVE = "invoice.status IN ('ISSUED','UNPAID','PARTIALLY_PAID','PAID','OVERDUE')";
    private static final String OUTSTANDING = """
                SELECT invoice.id,invoice.invoice_number,invoice.customer_id,c.name AS customer_name,
                       sale.warehouse_id,w.name AS warehouse_name,invoice.due_date,invoice.sales_order_id, invoice.total_amount,
                       GREATEST(invoice.total_amount
                           - COALESCE(payment.allocated, 0)
                           - COALESCE(credit.approved, 0), 0) AS outstanding
                FROM invoices invoice
                JOIN customers c ON c.id=invoice.customer_id
                LEFT JOIN sales_orders sale ON sale.id=invoice.sales_order_id
                LEFT JOIN warehouses w ON w.id=sale.warehouse_id
                LEFT JOIN LATERAL (
                    SELECT SUM(allocation.allocated_amount) AS allocated
                    FROM sales_ar_payment_totals allocation
                    JOIN payments payment ON payment.id = allocation.payment_id
                    WHERE allocation.invoice_id = invoice.id AND payment.status = 'RECORDED'
                ) payment ON TRUE
                LEFT JOIN LATERAL (
                    SELECT SUM(applied) AS approved FROM sales_ar_credit_totals
                    WHERE invoice_id = invoice.id
                ) credit ON TRUE
                """;

    public record Receivable(UUID orderId, BigDecimal total, BigDecimal outstanding) {}
    public record OpenInvoice(UUID id, String number, UUID customerId, String customerName,
                              UUID warehouseId, String warehouseName, LocalDate dueDate, BigDecimal outstanding) {}
}
