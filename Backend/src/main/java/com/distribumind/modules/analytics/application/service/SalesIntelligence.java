package com.distribumind.modules.analytics.application.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SalesIntelligence {
    private static final String FACTS = """
            WITH eligible AS (
              SELECT i.id,i.customer_id,i.issue_date,i.total_amount,o.warehouse_id
              FROM invoices i LEFT JOIN sales_orders o ON o.id=i.sales_order_id
              WHERE i.status IN ('ISSUED','UNPAID','PARTIALLY_PAID','PAID','OVERDUE')
                AND (CAST(:site AS uuid) IS NULL OR o.warehouse_id=:site)
                AND (CAST(:customer AS uuid) IS NULL OR i.customer_id=:customer)
            ), lines AS (
              SELECT e.customer_id,e.warehouse_id,e.issue_date AS day,item.product_id,
                     item.line_total AS billed,0::numeric AS credits,item.quantity,
            """ + ProfitabilityService.RECORDED_LINE_COST + """
                     AS cost,
                     1 AS invoice_line,0 AS adjustment,0 AS missing_product
              FROM eligible e JOIN invoice_items item ON item.invoice_id=e.id
              LEFT JOIN fulfilment_items fulfilment_item ON fulfilment_item.id=item.fulfilment_item_id
              LEFT JOIN inventory_operations op ON op.id=fulfilment_item.inventory_operation_id
              WHERE e.issue_date BETWEEN :start AND :end
            ), residual AS (
              SELECT e.customer_id,e.warehouse_id,e.issue_date AS day,null::uuid AS product_id,
                     e.total_amount-coalesce(SUM(l.line_total),0) AS billed,0::numeric AS credits,
                     null::numeric AS quantity,null::numeric AS cost,0 AS invoice_line,0 AS adjustment,
                     1 AS missing_product
              FROM eligible e LEFT JOIN invoice_items l ON e.id=l.invoice_id
              WHERE e.issue_date BETWEEN :start AND :end
              GROUP BY e.id,e.customer_id,e.warehouse_id,e.issue_date,e.total_amount
              HAVING e.total_amount <> coalesce(SUM(l.line_total),0) OR count(l.id)=0
            ), approved AS (
              SELECT e.customer_id,e.warehouse_id,(n.created_at AT TIME ZONE 'Africa/Cairo')::date AS day,
                     CASE WHEN custody.products=1 THEN custody.product_id END AS product_id,
                     0::numeric AS billed,n.amount AS credits,null::numeric AS quantity,
                     CASE WHEN custody.lined>0 AND custody.missing=0 THEN -coalesce(custody.restored,0) END AS cost,
                     0 AS invoice_line,1 AS adjustment,CASE WHEN custody.products<>1 THEN 1 ELSE 0 END AS missing_product
              FROM eligible e JOIN credit_notes n ON n.invoice_id=e.id AND n.status='APPROVED'
              CROSS JOIN LATERAL (
                SELECT count(DISTINCT item.product_id) AS products,(array_agg(item.product_id ORDER BY item.product_id))[1] AS product_id,
                       count(*) AS lined, SUM(c.original_value) FILTER(WHERE item.disposition='RESTOCKABLE') AS restored,
                       COUNT(*) FILTER(WHERE item.disposition='RESTOCKABLE' AND c.original_value IS NULL) AS missing
                FROM return_items item LEFT JOIN sales_return_custody c ON c.return_item_id=item.id
                WHERE item.return_id=n.return_id AND item.disposition IN ('RESTOCKABLE','DAMAGED')
              ) custody
              WHERE (n.created_at AT TIME ZONE 'Africa/Cairo')::date BETWEEN :start AND :end
            ), facts AS (
              SELECT * FROM lines UNION ALL SELECT * FROM residual UNION ALL SELECT * FROM approved
            ), selected AS (
              SELECT * FROM facts WHERE CAST(:product AS uuid) IS NULL OR product_id=:product
            )
            """;
    private static final String MEASURES = """
            coalesce(sum(billed),0) AS billed,coalesce(sum(credits),0) AS credits,
            coalesce(sum(billed-credits),0) AS net,
            CASE WHEN count(*) FILTER(WHERE cost IS NULL)=0 THEN coalesce(round(sum(cost),2),0) END AS cost,
            count(*) FILTER(WHERE cost IS NULL) AS missing_cost,
            coalesce(sum(invoice_line),0) AS invoice_lines,coalesce(sum(adjustment),0) AS adjustments
            """;
    private final NamedParameterJdbcTemplate jdbc;

    SalesIntelligence(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Report report(LocalDate from, LocalDate to, UUID site, UUID customer, UUID product) {
        int days = Math.toIntExact(ChronoUnit.DAYS.between(from, to) + 1);
        var args = parameters(from, to, site, customer, product);
        var previous = parameters(from.minusDays(days), from.minusDays(1), site, customer, product);
        var summary = totals(args);
        var before = totals(previous);
        boolean unassigned = unattributed(args);
        boolean previousUnassigned = product != null && unattributed(previous);
        BigDecimal growth = before.net().signum() <= 0 || product != null && (unassigned || previousUnassigned)
                ? null : pct(summary.net().subtract(before.net()), before.net());
        var daily = jdbc.query(FACTS + """
                SELECT day, """ + MEASURES + """
                FROM selected GROUP BY day ORDER BY day
                """, args, (row, index) -> {
            var money = product != null && unassigned ? withoutAdjusted(amounts(row)) : amounts(row);
            return new Trend(row.getObject("day", LocalDate.class), money.net(),
                    money.contribution(), money.missingCost());
        });
        var products = rank(args, "s.product_id", "concat_ws(' · ',p.sku,p.name)",
                "LEFT JOIN products p ON p.id=s.product_id", summary, true, unassigned);
        var customers = rank(args, "s.customer_id", "c.name", "JOIN customers c ON c.id=s.customer_id", summary, false, product != null && unassigned);
        var sites = rank(args, "s.warehouse_id", "w.name", "LEFT JOIN warehouses w ON w.id=s.warehouse_id", summary, false, product != null && unassigned);
        var quantity = jdbc.queryForList(FACTS + """
                SELECT u.code AS unit,SUM(quantity) AS quantity
                FROM selected s JOIN products p ON s.product_id=p.id JOIN units u ON u.id=p.unit_id
                WHERE s.quantity IS NOT NULL GROUP BY u.code ORDER BY u.code
                """, args);
        return new Report(product != null && unassigned ? withoutAdjusted(summary) : summary,
                previousUnassigned ? withoutAdjusted(before) : before, from.minusDays(days), from.minusDays(1), growth, unassigned, daily,
                products, customers, sites, quantity);
    }

    private boolean unattributed(MapSqlParameterSource parameters) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                FACTS + "SELECT EXISTS(SELECT 1 FROM facts WHERE missing_product=1)", parameters, Boolean.class));
    }

    private static Amounts withoutAdjusted(Amounts value) {
        return new Amounts(value.billed(), value.credits(), null, null, null, null,
                value.missingCost(), value.invoiceLines(), value.adjustments());
    }

    private Amounts totals(MapSqlParameterSource args) {
        return jdbc.queryForObject(FACTS + "SELECT " + MEASURES + " FROM selected", args, (row, i) -> amounts(row));
    }

    private List<Rank> rank(MapSqlParameterSource args, String id, String label, String join, Amounts summary,
                            boolean byProduct, boolean incomplete) {
        // Dimension fragments are fixed by the callers above. Request values remain bound parameters.
        return jdbc.query(FACTS + "SELECT " + id + " AS id, " + label + " AS label, " + MEASURES
                + " FROM selected s " + join + " GROUP BY 1,2 ORDER BY net DESC, id NULLS LAST LIMIT 100", args,
                (row, index) -> {
                    var value = amounts(row);
                    UUID key = row.getObject("id", UUID.class);
                    String name = row.getString("label");
                    if (key == null) name = "Unattributed";
                    return new Rank(key, name, incomplete && (!byProduct || key != null) ? withoutAdjusted(value) : value,
                            !incomplete && summary.net().signum() > 0 && value.net().signum() >= 0
                                    ? pct(value.net(), summary.net()) : null);
                });
    }

    private static Amounts amounts(java.sql.ResultSet row) throws java.sql.SQLException {
        BigDecimal net = row.getBigDecimal("net");
        BigDecimal cost = row.getBigDecimal("cost");
        BigDecimal gross = cost == null ? null : net.subtract(cost);
        return new Amounts(row.getBigDecimal("billed"), row.getBigDecimal("credits"), net, cost, gross,
                gross == null || net.signum() <= 0 ? null : pct(gross, net),
                row.getLong("missing_cost"), row.getLong("invoice_lines"), row.getLong("adjustments"));
    }

    static BigDecimal pct(BigDecimal amount, BigDecimal base) {
        return amount.multiply(BigDecimal.valueOf(100)).divide(base, 2, RoundingMode.HALF_UP);
    }

    static MapSqlParameterSource parameters(LocalDate from, LocalDate to, UUID site, UUID customer, UUID product) {
        return new MapSqlParameterSource().addValue("start", from).addValue("end", to)
                .addValue("site", site).addValue("customer", customer).addValue("product", product);
    }

    public record Amounts(BigDecimal billed, BigDecimal credits, BigDecimal net, BigDecimal cost,
                   BigDecimal contribution, BigDecimal margin, long missingCost, long invoiceLines, long adjustments) {}
    public record Rank(UUID id, String name, Amounts amounts, BigDecimal concentration) {}
    public record Trend(LocalDate date, BigDecimal net, BigDecimal contribution, long missingCost) {}
    public record Report(Amounts current, Amounts previous, LocalDate previousFrom, LocalDate previousTo, BigDecimal growth,
                  boolean unattributedProducts, List<Trend> daily, List<Rank> products, List<Rank> customers,
                  List<Rank> warehouses, List<Map<String,Object>> quantities) {}
}
