package com.distribumind.modules.analytics.application.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class WorkspaceAnalytics {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Africa/Cairo");
    private static final String ISSUED = "('ISSUED','UNPAID','PARTIALLY_PAID','PAID','OVERDUE')";
    private final JdbcTemplate jdbc;

    public WorkspaceAnalytics(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Report report(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 366
                || from.getYear() < 1900 || to.getYear() > 2200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid date range of up to 367 days.");
        }
        var trend = jdbc.queryForList("""
                WITH activity AS (
                    SELECT issue_date AS day, SUM(total_amount) AS revenue, COUNT(*) AS invoices,
                        0 AS orders, 0 AS receipts, 0 AS stops, 0 AS payments
                    FROM invoices WHERE issue_date BETWEEN ? AND ? AND status IN ('ISSUED','UNPAID','PARTIALLY_PAID','PAID','OVERDUE')
                    GROUP BY issue_date
                    UNION ALL SELECT order_date, 0, 0, COUNT(*), 0, 0, 0 FROM purchase_orders WHERE order_date BETWEEN ? AND ? GROUP BY order_date
                    UNION ALL SELECT received_date, 0, 0, 0, COUNT(*), 0, 0 FROM goods_receipts
                        WHERE received_date BETWEEN ? AND ? AND status='POSTED' GROUP BY received_date
                    UNION ALL SELECT p.planned_date, 0, 0, 0, 0, COUNT(*), 0 FROM delivery_stops s JOIN delivery_plans p ON p.id=s.plan_id
                        WHERE p.planned_date BETWEEN ? AND ? AND p.status='COMPLETED' AND s.status='DELIVERED' AND s.delivered_at IS NOT NULL GROUP BY p.planned_date
                    UNION ALL SELECT payment_date, 0, 0, 0, 0, 0, SUM(amount) FROM payments
                        WHERE payment_date BETWEEN ? AND ? AND status='RECORDED' GROUP BY payment_date
                ) SELECT day::text AS date, SUM(revenue) AS revenue, SUM(invoices) AS invoices, SUM(orders) AS orders,
                    SUM(receipts) AS receipts, SUM(stops) AS stops, SUM(payments) AS payments FROM activity GROUP BY day ORDER BY day
                """, from,to,from,to,from,to,from,to,from,to);
        var salesStatuses = jdbc.queryForList("""
                SELECT status AS label, COUNT(*) AS value FROM sales_orders
                WHERE order_date BETWEEN ? AND ? GROUP BY status ORDER BY value DESC, label
                """, from,to);
        var purchaseStatuses = jdbc.queryForList("""
                SELECT status AS label, COUNT(*) AS value FROM purchase_orders
                WHERE order_date BETWEEN ? AND ? GROUP BY status ORDER BY value DESC, label
                """, from,to);
        var products = rankedSales("p", "JOIN products p ON p.id=l.product_id", from,to);
        var categories = rankedSales("c", "JOIN products p ON p.id=l.product_id JOIN categories c ON c.id=p.category_id", from,to);
        var warehouses = jdbc.queryForList("""
                SELECT w.id, w.name AS label, COUNT(*) FILTER (WHERE b.quantity>0) AS value
                FROM stock_balances b JOIN warehouses w ON w.id=b.warehouse_id
                GROUP BY w.id,w.name ORDER BY value DESC,label,id LIMIT 12
                """);
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        var receivables = jdbc.queryForList("""
                WITH totals AS (
                  SELECT i.due_date, GREATEST(i.total_amount
                    - COALESCE((SELECT SUM(a.allocated_amount) FROM payment_allocations a JOIN payments p ON p.id=a.payment_id
                      WHERE a.invoice_id=i.id AND p.status='RECORDED'),0)
                    - COALESCE((SELECT SUM(c.amount) FROM credit_notes c WHERE c.invoice_id=i.id AND c.status='APPROVED'),0),0) AS balance
                  FROM invoices i WHERE i.status IN ('ISSUED','UNPAID','PARTIALLY_PAID','PAID','OVERDUE')
                ), aged AS (SELECT CAST(? AS date)-due_date AS age, balance FROM totals WHERE balance>0)
                SELECT CASE WHEN age<=0 THEN 'Current' WHEN age<=30 THEN '1–30 days' WHEN age<=60 THEN '31–60 days'
                  WHEN age<=90 THEN '61–90 days' ELSE '91+ days' END AS label, SUM(balance) AS value
                FROM aged GROUP BY label ORDER BY MIN(age)
                """, today);
        var inventory = jdbc.queryForMap("""
                SELECT SUM(known_value) AS knownvalue,
                    COUNT(*) FILTER(WHERE quantity>0 AND valuation_state<>'KNOWN') AS unknownbalances
                FROM stock_balances
                """);
        var values = new LinkedHashMap<String,Object>();
        values.put("receivables", receivables.stream().map(row -> (BigDecimal) row.get("value")).reduce(BigDecimal.ZERO, BigDecimal::add));
        long unknown = ((Number) inventory.get("unknownbalances")).longValue();
        values.put("inventoryKnownValueSubtotal", inventory.get("knownvalue"));
        values.put("inventoryValue", unknown == 0
                ? java.util.Objects.requireNonNullElse(inventory.get("knownvalue"), BigDecimal.ZERO) : null);
        values.put("unvaluedBalances", inventory.get("unknownbalances"));
        BigDecimal transit = jdbc.queryForObject("SELECT coalesce(sum(remaining_value),0) FROM transfer_custody",
                BigDecimal.class);
        long unknownTransit = jdbc.queryForObject("""
                SELECT count(*) FROM stock_transfers WHERE status='IN_TRANSIT' AND b2_revision IS NULL
                """, Long.class);
        values.put("inTransitKnownValueSubtotal", transit);
        values.put("unvaluedTransitTransfers", unknownTransit);
        values.put("companyInventoryValue", unknown == 0 && unknownTransit == 0
                ? ((BigDecimal) values.get("inventoryValue")).add(transit) : null);
        values.put("pendingSales", jdbc.queryForObject("""
                SELECT COUNT(*) FROM sales_orders WHERE status IN ('DRAFT','CONFIRMED','PARTIALLY_FULFILLED')
                """, Long.class));
        var customers = jdbc.queryForList("""
                SELECT c.id,c.name AS label,SUM(i.total_amount) AS value
                FROM invoices i JOIN customers c ON c.id=i.customer_id
                WHERE i.issue_date BETWEEN ? AND ? AND i.status IN
                """ + ISSUED + " GROUP BY c.id,c.name ORDER BY value DESC,label,id LIMIT 8", from,to);
        var suppliers = jdbc.queryForList("""
                SELECT s.id,s.name AS label,round(SUM(l.accepted_quantity * item.unit_cost),2) AS value
                FROM goods_receipts r JOIN goods_receipt_items l ON l.goods_receipt_id=r.id
                JOIN purchase_order_items item ON item.id=l.purchase_order_item_id
                JOIN purchase_orders p ON p.id=r.purchase_order_id JOIN suppliers s ON s.id=p.supplier_id
                WHERE r.status='POSTED' AND r.received_date BETWEEN ? AND ?
                GROUP BY s.id,s.name ORDER BY value DESC,label,id LIMIT 8
                """, from,to);
        var inventoryCategories = jdbc.queryForList("""
                SELECT c.id,c.name AS label,SUM(b.known_value) AS value
                FROM stock_balances b JOIN products p ON p.id=b.product_id JOIN categories c ON c.id=p.category_id
                WHERE b.valuation_state='KNOWN' AND b.quantity>0 GROUP BY c.id,c.name ORDER BY value DESC,label,id LIMIT 12
                """);
        var receiptValue = jdbc.queryForList("""
                SELECT r.received_date::text AS date,round(SUM(l.accepted_quantity * item.unit_cost),2) AS value
                FROM goods_receipts r JOIN goods_receipt_items l ON l.goods_receipt_id=r.id
                JOIN purchase_order_items item ON item.id=l.purchase_order_item_id
                WHERE r.status='POSTED' AND r.received_date BETWEEN ? AND ?
                GROUP BY r.received_date ORDER BY r.received_date
                """, from,to);
        var stockMoves = jdbc.queryForList("""
                SELECT (created_at AT TIME ZONE 'Africa/Cairo')::date::text AS date,
                       COUNT(*) FILTER (WHERE quantity_delta>0) AS inbound,
                       COUNT(*) FILTER (WHERE quantity_delta<0) AS outbound
                FROM stock_movements
                WHERE created_at >= (?::date::timestamp AT TIME ZONE 'Africa/Cairo')
                  AND created_at < ((?::date + 1)::timestamp AT TIME ZONE 'Africa/Cairo')
                GROUP BY 1 ORDER BY 1
                """, from,to);
        var transfers = jdbc.queryForList("""
                SELECT (posted_at AT TIME ZONE 'Africa/Cairo')::date::text AS date,COUNT(*) AS value
                FROM stock_transfers
                WHERE status='POSTED' AND posted_at >= (?::date::timestamp AT TIME ZONE 'Africa/Cairo')
                  AND posted_at < ((?::date + 1)::timestamp AT TIME ZONE 'Africa/Cairo')
                GROUP BY 1 ORDER BY 1
                """, from,to);
        var outcomes = jdbc.queryForList("""
                SELECT s.status AS label, count(*) AS value
                FROM delivery_stops s JOIN delivery_plans p ON p.id=s.plan_id
                WHERE p.planned_date BETWEEN ? AND ? AND p.status IN ('DISPATCHED','COMPLETED')
                  AND s.status IN ('DELIVERED','FAILED','PENDING')
                GROUP BY s.status ORDER BY s.status
                """, from,to);
        var finance = invoiceComposition(from,to);
        return new Report(values, trend, salesStatuses, purchaseStatuses, products, categories, warehouses, receivables,
                Map.of("customers",customers,"suppliers",suppliers,"inventoryCategories",inventoryCategories,
                        "receiptValue",receiptValue,"stockMoves",stockMoves,"transfers",transfers,
                        "deliveryOutcomes",outcomes,"invoiceComposition",finance));
    }

    private List<Map<String,Object>> invoiceComposition(LocalDate from, LocalDate to) {
        return jdbc.queryForList("""
                WITH balances AS (
                    SELECT i.total_amount,
                        LEAST(i.total_amount,COALESCE((SELECT SUM(a.allocated_amount) FROM payment_allocations a
                            JOIN payments p ON p.id=a.payment_id WHERE a.invoice_id=i.id AND p.status='RECORDED'),0)) AS paid,
                        COALESCE((SELECT SUM(c.amount) FROM credit_notes c WHERE c.invoice_id=i.id AND c.status='APPROVED'),0) AS credit
                    FROM invoices i WHERE i.issue_date BETWEEN ? AND ? AND i.status IN
                """ + ISSUED + """
                ), totals AS (
                    SELECT SUM(paid) AS paid,
                        SUM(LEAST(total_amount-paid,credit)) AS credited,
                        SUM(GREATEST(total_amount-paid-credit,0)) AS outstanding
                    FROM balances
                )
                SELECT label,value FROM totals CROSS JOIN LATERAL
                    (VALUES ('Allocated payments',paid),('Approved credits',credited),('Outstanding',outstanding)) m(label,value)
                WHERE value>0
                """, from,to);
    }

    private List<Map<String,Object>> rankedSales(String alias, String join, LocalDate from, LocalDate to) {
        return jdbc.queryForList("SELECT " + alias + ".id, " + alias + ".name AS label, SUM(l.line_total) AS value FROM invoice_items l " +
                "JOIN invoices i ON i.id=l.invoice_id " + join + " WHERE i.issue_date BETWEEN ? AND ? AND i.status IN " +
                ISSUED + " GROUP BY " + alias + ".id," + alias + ".name ORDER BY value DESC,label,id LIMIT 8", from,to);
    }

    public record Report(Map<String,Object> current, List<Map<String,Object>> trend,
                         List<Map<String,Object>> salesStatuses, List<Map<String,Object>> purchaseStatuses,
                         List<Map<String,Object>> products, List<Map<String,Object>> categories,
                         List<Map<String,Object>> warehouses, List<Map<String,Object>> receivables,
                         Map<String,List<Map<String,Object>>> detailed) {}
}
