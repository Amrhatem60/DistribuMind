package com.distribumind.modules.analytics.application.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProfitabilityService {
    static final String RECORDED_LINE_COST = """
            CASE WHEN op.id IS NOT NULL
                THEN -op.carrying_value_delta * item.quantity / NULLIF(fulfilment_item.quantity,0)
                ELSE ROUND(item.quantity * fulfilment_item.unit_cost,2) END
            """;
    private final JdbcTemplate jdbc;

    public ProfitabilityService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Report report(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End date precedes the start date");
        List<ProductProfit> products = jdbc.query("""
                SELECT item.product_id, product.name, product.sku, SUM(item.line_total) AS sales,
                    SUM(item.discount_amount) AS discounts,
                    SUM(
                """ + RECORDED_LINE_COST + """
                    ) AS costs,
                    COUNT(*) FILTER (WHERE CASE WHEN op.id IS NOT NULL THEN op.carrying_value_delta IS NULL
                        ELSE fulfilment_item.unit_cost IS NULL END) AS missing
                FROM invoices invoice JOIN invoice_items item ON item.invoice_id = invoice.id
                JOIN products product ON product.id = item.product_id
                LEFT JOIN fulfilment_items fulfilment_item ON fulfilment_item.id = item.fulfilment_item_id
                LEFT JOIN inventory_operations op ON op.id=fulfilment_item.inventory_operation_id
                WHERE invoice.issue_date BETWEEN ? AND ?
                    AND invoice.status IN ('ISSUED', 'UNPAID', 'PARTIALLY_PAID', 'PAID', 'OVERDUE')
                GROUP BY item.product_id, product.name, product.sku
                ORDER BY product.name, product.sku
                """, (rs, row) -> {
            BigDecimal sales = rs.getBigDecimal("sales");
            long missing = rs.getLong("missing");
            BigDecimal cost = missing == 0 ? money(rs.getBigDecimal("costs")) : null;
            return new ProductProfit(rs.getObject("product_id", UUID.class), rs.getString("name"), rs.getString("sku"),
                    sales, rs.getBigDecimal("discounts"), cost, cost == null ? null : money(sales.subtract(cost)), missing);
        }, from, to);
        BigDecimal sales = products.stream().map(ProductProfit::invoicedSales).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal issuedHeaderSales = jdbc.queryForObject("""
                SELECT COALESCE(SUM(total_amount),0) FROM invoices WHERE issue_date BETWEEN ? AND ?
                  AND status IN ('ISSUED','UNPAID','PARTIALLY_PAID','PAID','OVERDUE')
                """, BigDecimal.class, from, to);
        long missing = products.stream().mapToLong(ProductProfit::linesWithoutCost).sum();
        BigDecimal cost = missing == 0
                ? products.stream().map(ProductProfit::costOfGoods).reduce(BigDecimal.ZERO, BigDecimal::add) : null;
        BigDecimal gross = cost == null ? null : money(sales.subtract(cost));
        BigDecimal margin = gross == null || sales.signum() == 0 ? null
                : gross.multiply(BigDecimal.valueOf(100)).divide(sales, 2, RoundingMode.HALF_UP);
        BigDecimal deliveryCost = jdbc.queryForObject("""
                SELECT SUM(delivery_cost) FROM delivery_plans WHERE status = 'COMPLETED'
                  AND (completed_at AT TIME ZONE 'Africa/Cairo')::date BETWEEN ? AND ?
                """, BigDecimal.class, from, to);
        BigDecimal returns = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM credit_notes WHERE status = 'APPROVED'
                  AND (created_at AT TIME ZONE 'Africa/Cairo')::date BETWEEN ? AND ?
                """, BigDecimal.class, from, to);
        var value = jdbc.queryForObject("""
                SELECT COALESCE(SUM(custody.original_value) FILTER (WHERE item.disposition='RESTOCKABLE'),0) AS restored,
                    COUNT(*) FILTER (WHERE item.disposition='RESTOCKABLE' AND custody.original_value IS NULL) AS missing,
                    COUNT(*) FILTER (WHERE custody.disposition='DAMAGED') AS damaged
                FROM credit_notes note JOIN return_items item ON item.return_id=note.return_id
                LEFT JOIN sales_return_custody custody ON custody.return_item_id=item.id
                WHERE note.status='APPROVED' AND (note.created_at AT TIME ZONE 'Africa/Cairo')::date BETWEEN ? AND ?
                """, (row, index) -> new RestoredCost(row.getBigDecimal("restored"), row.getLong("missing"), row.getLong("damaged")),
                from, to);
        BigDecimal restored = value.missing() == 0 ? money(value.amount()) : null;
        BigDecimal adjustedGross = gross == null || restored == null ? null : money(gross.subtract(returns).add(restored));
        return new Report(from, to, money(sales), cost, gross, margin, missing, products, deliveryCost, returns,
                restored, adjustedGross, value.missing(), value.damaged(), money(issuedHeaderSales),
                money(issuedHeaderSales.subtract(sales)));
    }

    private BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    public record ProductProfit(UUID productId, String productName, String sku, BigDecimal invoicedSales,
                                BigDecimal discounts, BigDecimal costOfGoods, BigDecimal grossProfit,
                                long linesWithoutCost) {}

    public record Report(LocalDate from, LocalDate to, BigDecimal invoicedSales, BigDecimal costOfGoods,
                         BigDecimal grossProfit, BigDecimal grossMarginPercent, long linesWithoutCost,
                         List<ProductProfit> products, BigDecimal recordedDeliveryCost, BigDecimal approvedReturnCredits,
                         BigDecimal restoredSellableCost, BigDecimal grossAfterPostedReturns,
                         long returnsWithoutCapturedCost, long damagedCustodyLines,
                         BigDecimal issuedHeaderSales, BigDecimal headerLineDifference) {}

    private record RestoredCost(BigDecimal amount, long missing, long damaged) {}
}
