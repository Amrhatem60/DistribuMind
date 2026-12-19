package com.distribumind.modules.analytics.application.service;

import com.distribumind.modules.finance.application.service.CreditExposureService;
import com.distribumind.modules.finance.infrastructure.persistence.ReceivablesRepository;
import com.distribumind.modules.finance.infrastructure.persistence.ReceivablesRepository.OpenInvoice;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BusinessIntelligence {
    private final NamedParameterJdbcTemplate jdbc;
    private final WarehouseAccess access;
    private final SalesIntelligence sales;
    private final ReceivablesRepository receivables;
    private final CreditExposureService credit;
    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    public BusinessIntelligence(NamedParameterJdbcTemplate jdbc, WarehouseAccess access, SalesIntelligence sales,
                                ReceivablesRepository receivables, CreditExposureService credit) {
        this.jdbc = jdbc;
        this.access = access;
        this.sales = sales;
        this.receivables = receivables;
        this.credit = credit;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Report report(LocalDate from, LocalDate to, UUID warehouse, UUID product, UUID customer) {
        var args = arguments(from, to, warehouse, product, customer);
        var asOf = (LocalDate) args.getValue("asOf");
        return new Report(from, to, asOf, sales.report(from, to, warehouse, customer, product),
                inventory(args), procurement(args), delivery(args), receivables(warehouse, customer, asOf),
                warehouse == null ? cash(args) : null, customer == null ? null : creditStatus(customer), choices());
    }

    private MapSqlParameterSource arguments(LocalDate from, LocalDate to, UUID warehouse, UUID product, UUID customer) {
        if (from == null || to == null || from.getYear() < 1901 || to.getYear() > 2200
                || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 366) {
            throw new IllegalArgumentException("Choose an ordered range of up to 367 calendar days.");
        }
        if (warehouse != null) {
            access.requireRead(warehouse);
            if (jdbc.queryForList("SELECT id FROM warehouses WHERE id=:id", Map.of("id", warehouse)).isEmpty()) {
                throw WarehouseAccess.missing();
            }
        }
        return SalesIntelligence.parameters(from, to, warehouse, customer, product).addValue("asOf", LocalDate.now(CAIRO));
    }

    public enum Section { SALES, INVENTORY, PROCUREMENT, DELIVERY, RECEIVABLES }

    @PreAuthorize("hasAnyRole('MANAGER','FINANCE','SUPER_ADMIN')")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Report section(Section section, LocalDate from, LocalDate to, UUID warehouse, UUID product, UUID customer) {
        var args = arguments(from, to, warehouse, product, customer);
        var asOf = (LocalDate) args.getValue("asOf");
        return new Report(from, to, asOf, section == Section.SALES ? sales.report(from, to, warehouse, customer, product) : null,
                section == Section.INVENTORY ? inventory(args) : null,
                section == Section.PROCUREMENT ? procurement(args) : null,
                section == Section.DELIVERY ? delivery(args) : null,
                section == Section.RECEIVABLES ? receivables(warehouse, customer, asOf) : null,
                section == Section.RECEIVABLES && warehouse == null ? cash(args) : null,
                section == Section.RECEIVABLES && customer != null ? creditStatus(customer) : null, null);
    }

    @PreAuthorize("hasAnyRole('MANAGER','FINANCE','SUPER_ADMIN')")
    @Transactional(readOnly = true)
    public List<Map<String,Object>> availability(UUID warehouse, UUID product) {
        if (warehouse != null) access.requireRead(warehouse);
        return jdbc.queryForList("""
                SELECT warehouse_name,available,unit FROM inventory_stock_health
                WHERE product_id=:product AND (CAST(:site AS uuid) IS NULL OR warehouse_id=:site)
                ORDER BY available DESC NULLS LAST,warehouse_id LIMIT 4
                """, new MapSqlParameterSource().addValue("site", warehouse).addValue("product", product));
    }

    private CreditStatus creditStatus(UUID customer) {
        var account = credit.get(customer, false);
        return new CreditStatus(account, account.creditLimit().signum() <= 0 ? null
                : SalesIntelligence.pct(account.exposure(), account.creditLimit()));
    }

    private Inventory inventory(MapSqlParameterSource args) {
        String scope = """
                WHERE (CAST(:site AS uuid) IS NULL OR b.warehouse_id=:site)
                  AND (CAST(:product AS uuid) IS NULL OR b.product_id=:product)
                """;
        var totals = inventoryValuation(args);
        var quantity = jdbc.queryForList("""
                SELECT u.code AS unit, sum(b.quantity) AS physical, sum(b.reserved_qty) AS reserved,
                       sum(b.quantity-b.reserved_qty) AS available
                FROM stock_balances b JOIN products p ON p.id=b.product_id JOIN units u ON u.id=p.unit_id
                """ + scope + " GROUP BY u.code ORDER BY u.code", args);
        var health = jdbc.queryForList("""
                SELECT h.status,count(*) AS balances FROM inventory_stock_health h
                WHERE (CAST(:site AS uuid) IS NULL OR h.warehouse_id=:site)
                  AND (CAST(:product AS uuid) IS NULL OR h.product_id=:product)
                GROUP BY h.status ORDER BY h.status
                """, args);
        var stockAlerts = jdbc.queryForList("""
                SELECT h.product_id,h.warehouse_id,h.sku,h.product_name,h.warehouse_name,h.unit,h.available,
                       h.reorder_level,h.status
                FROM inventory_stock_health h
                WHERE h.status IN ('LOW_STOCK','OUT_OF_STOCK','FULLY_RESERVED','UNKNOWN')
                  AND (CAST(:site AS uuid) IS NULL OR h.warehouse_id=:site)
                  AND (CAST(:product AS uuid) IS NULL OR h.product_id=:product)
                ORDER BY h.available NULLS LAST,h.sku,h.warehouse_id LIMIT 100
                """, args);
        var movements = jdbc.queryForList("""
                SELECT (m.created_at AT TIME ZONE 'Africa/Cairo')::date AS day,
                       count(*) FILTER(WHERE m.quantity_delta>0) AS inbound,
                       count(*) FILTER(WHERE m.quantity_delta<0) AS outbound
                FROM stock_movements m
                WHERE (m.created_at AT TIME ZONE 'Africa/Cairo')::date BETWEEN :start AND :end
                  AND (CAST(:site AS uuid) IS NULL OR m.warehouse_id=:site)
                  AND (CAST(:product AS uuid) IS NULL OR m.product_id=:product)
                GROUP BY 1 ORDER BY 1
                """, args);
        var slow = jdbc.queryForList("""
                SELECT p.sku, p.name AS product, w.name AS warehouse, u.code AS unit,b.quantity,
                       activity.first_record,activity.last_sale
                FROM stock_balances b JOIN products p ON p.id=b.product_id JOIN units u ON u.id=p.unit_id
                JOIN warehouses w ON w.id=b.warehouse_id
                CROSS JOIN LATERAL (
                    SELECT min((m.created_at AT TIME ZONE 'Africa/Cairo')::date) AS first_record,
                           max((m.created_at AT TIME ZONE 'Africa/Cairo')::date) FILTER(WHERE m.movement_type='ISSUE_OUT') AS last_sale
                    FROM stock_movements m WHERE m.product_id=b.product_id AND m.warehouse_id=b.warehouse_id
                ) activity
                """ + scope + """
                  AND b.quantity-b.reserved_qty>0 AND activity.first_record<=CAST(:asOf AS date)-90
                  AND (activity.last_sale IS NULL OR activity.last_sale<CAST(:asOf AS date)-90)
                ORDER BY activity.last_sale NULLS FIRST,p.sku,w.id LIMIT 100
                """, args);
        return new Inventory(totals, quantity, health, stockAlerts, movements, slow);
    }

    Map<String,Object> inventoryValuation(UUID warehouse) {
        return inventoryValuation(new MapSqlParameterSource().addValue("site", warehouse).addValue("product", null));
    }

    private Map<String,Object> inventoryValuation(MapSqlParameterSource args) {
        return jdbc.queryForMap("""
                SELECT coalesce(sum(b.known_value),0) AS known_value,
                       count(*) FILTER(WHERE b.quantity>0 AND b.valuation_state<>'KNOWN') AS missing_value,
                       CASE WHEN count(*) FILTER(WHERE b.quantity>0 AND b.valuation_state<>'KNOWN')=0
                           THEN coalesce(sum(b.known_value),0) END AS carrying_value
                FROM stock_balances b
                WHERE (CAST(:site AS uuid) IS NULL OR b.warehouse_id=:site)
                  AND (CAST(:product AS uuid) IS NULL OR b.product_id=:product)
                """, args);
    }

    private Procurement procurement(MapSqlParameterSource args) {
        String observed = """
                WITH credited AS (
                    SELECT receipt_item_id,sum(accepted_quantity) AS accepted
                    FROM receipt_compensations GROUP BY receipt_item_id
                ), observed AS (
                    SELECT g.id,g.received_date,s.id AS supplier_id,s.name AS supplier,u.code AS unit,
                           i.accepted_quantity-coalesce(c.accepted,0) AS accepted,po.unit_cost
                    FROM goods_receipts g JOIN goods_receipt_items i ON i.goods_receipt_id=g.id
                    JOIN purchase_order_items po ON po.id=i.purchase_order_item_id
                    JOIN purchase_orders p ON p.id=po.purchase_order_id
                    JOIN suppliers s ON s.id=p.supplier_id
                    JOIN products item ON item.id=po.product_id JOIN units u ON u.id=item.unit_id
                    LEFT JOIN credited c ON c.receipt_item_id=i.id
                    WHERE g.status='POSTED' AND g.received_date BETWEEN :start AND :end
                      AND (CAST(:site AS uuid) IS NULL OR g.warehouse_id=:site)
                      AND (CAST(:product AS uuid) IS NULL OR po.product_id=:product)
                )
                """;
        var receipts = jdbc.queryForList(observed + """
                SELECT received_date AS day, COUNT(DISTINCT id) AS receipts,
                       round(sum(accepted*unit_cost),2) AS received_value
                FROM observed GROUP BY received_date ORDER BY 1
                """, args);
        var suppliers = jdbc.queryForList(observed + """
                SELECT supplier_id AS id,supplier,unit,sum(accepted) AS accepted,
                       round(sum(accepted*unit_cost),2) AS received_value
                FROM observed GROUP BY supplier_id,supplier,unit ORDER BY received_value DESC,supplier_id,unit LIMIT 100
                """, args);
        var commitments = jdbc.queryForList("""
                WITH receipt AS (
                    SELECT line_id,sum(gross_physical-compensated_accepted-compensated_rejected) AS physical,
                           sum(gross_accepted-compensated_accepted) AS accepted
                    FROM procurement_line_receipt_totals
                    GROUP BY line_id
                )
                SELECT s.id,s.name AS supplier,u.code AS unit,count(DISTINCT po.id) AS orders,
                       sum(i.quantity) AS ordered,coalesce(sum(r.physical),0) AS received,
                       coalesce(sum(r.accepted),0) AS accepted,
                       sum(greatest(i.quantity-coalesce(r.physical,0),0)) AS outstanding,
                       round(sum(greatest(i.quantity-coalesce(r.physical,0),0)*i.unit_cost),2) AS commitment
                FROM purchase_orders po JOIN suppliers s ON s.id=po.supplier_id
                JOIN purchase_order_items i ON i.purchase_order_id=po.id
                JOIN products p ON p.id=i.product_id JOIN units u ON u.id=p.unit_id
                LEFT JOIN receipt r ON r.line_id=i.id
                WHERE po.status IN ('APPROVED','PARTIALLY_RECEIVED')
                  AND po.order_date BETWEEN :start AND :end
                  AND (CAST(:product AS uuid) IS NULL OR i.product_id=:product)
                  AND CAST(:site AS uuid) IS NULL
                GROUP BY s.id,s.name,u.code ORDER BY commitment DESC,s.id,u.code LIMIT 100
                """, args);
        var receiving = jdbc.queryForList("""
                SELECT u.code AS unit,round(sum(b.remaining),3) AS remaining
                FROM receiving_allocation_balances b
                JOIN receiving_plans plan ON plan.id=b.plan_id
                JOIN purchase_orders po ON po.id=plan.purchase_order_id
                JOIN purchase_order_items i ON i.id=b.order_item_id
                JOIN products p ON p.id=i.product_id JOIN units u ON u.id=p.unit_id
                WHERE plan.state='ACTIVE' AND po.status IN ('APPROVED','PARTIALLY_RECEIVED')
                  AND po.order_date BETWEEN :start AND :end
                  AND (CAST(:site AS uuid) IS NULL OR b.warehouse_id=:site)
                  AND (CAST(:product AS uuid) IS NULL OR i.product_id=:product)
                GROUP BY u.code ORDER BY u.code
                """, args);
        return new Procurement(receipts, commitments, receiving, suppliers);
    }

    private List<Map<String,Object>> delivery(MapSqlParameterSource args) {
        return jdbc.queryForList("""
                SELECT plan.planned_date AS day,
                  count(*) FILTER(WHERE stop.status='DELIVERED' AND stop.delivered_at IS NOT NULL) AS delivered,
                  count(*) FILTER(WHERE stop.status='DELIVERED'
                    AND (stop.delivered_at AT TIME ZONE 'Africa/Cairo')::date<=plan.planned_date) AS on_time,
                  count(*) FILTER(WHERE stop.status='FAILED') AS failed,
                  count(*) FILTER(WHERE stop.status='PENDING') AS outstanding
                FROM delivery_stops stop JOIN delivery_plans plan ON plan.id=stop.plan_id
                JOIN sales_orders o ON o.id=stop.sales_order_id
                WHERE plan.planned_date BETWEEN :start AND :end
                  AND plan.status IN ('DRAFT','PLANNED','ASSIGNED','DISPATCHED','COMPLETED')
                  AND (CAST(:site AS uuid) IS NULL OR o.warehouse_id=:site)
                  AND (CAST(:customer AS uuid) IS NULL OR o.customer_id=:customer)
                GROUP BY plan.planned_date ORDER BY 1
                """, args);
    }

    private Receivables receivables(UUID warehouse, UUID customer, LocalDate asOf) {
        var rows = receivables.openForReport(warehouse, customer);
        Map<String, BigDecimal> buckets = new LinkedHashMap<>();
        for (String label : List.of("Current","1–30","31–60","61–90","91+")) buckets.put(label, BigDecimal.ZERO);
        for (OpenInvoice invoice : rows) {
            buckets.merge(ageBucket(ChronoUnit.DAYS.between(invoice.dueDate(), asOf)), invoice.outstanding(), BigDecimal::add);
        }
        BigDecimal total = buckets.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal overdue = total.subtract(buckets.get("Current"));
        var byCustomer = customerBalances(rows);
        var overdueCustomers = customerBalances(rows.stream().filter(row -> row.dueDate().isBefore(asOf)).toList());
        var sites = rows.stream().collect(Collectors.groupingBy(row -> new Site(row.warehouseId(), row.warehouseName()),
                Collectors.reducing(BigDecimal.ZERO, OpenInvoice::outstanding, BigDecimal::add)));
        var bySite = sites.entrySet().stream().map(e -> new CustomerBalance(e.getKey().id(),
                e.getKey().name() == null ? "Unattributed" : e.getKey().name(), e.getValue()))
                .sorted(java.util.Comparator.comparing(CustomerBalance::outstanding).reversed()
                        .thenComparing(CustomerBalance::name)).limit(100).toList();
        var upcoming = rows.stream().filter(row -> !row.dueDate().isBefore(asOf)
                        && !row.dueDate().isAfter(asOf.plusDays(30)))
                .collect(Collectors.groupingBy(OpenInvoice::dueDate, java.util.TreeMap::new,
                        Collectors.reducing(BigDecimal.ZERO, OpenInvoice::outstanding, BigDecimal::add)));
        return new Receivables(total, overdue, total.signum() == 0 ? null : SalesIntelligence.pct(overdue, total),
                buckets, rows.stream().limit(100).toList(), rows.size(), byCustomer, bySite, upcoming, overdueCustomers);
    }

    private List<CustomerBalance> customerBalances(List<OpenInvoice> rows) {
        var accounts = rows.stream().collect(Collectors.groupingBy(
                row -> new Site(row.customerId(), row.customerName()),
                Collectors.reducing(BigDecimal.ZERO, OpenInvoice::outstanding, BigDecimal::add)));
        return accounts.entrySet().stream().map(entry ->
                        new CustomerBalance(entry.getKey().id(), entry.getKey().name(), entry.getValue()))
                .sorted(java.util.Comparator.comparing(CustomerBalance::outstanding).reversed().thenComparing(CustomerBalance::id))
                .limit(100).toList();
    }

    static String ageBucket(long overdueDays) {
        if (overdueDays <= 0) return "Current";
        if (overdueDays <= 30) return "1–30";
        if (overdueDays <= 60) return "31–60";
        if (overdueDays <= 90) return "61–90";
        return "91+";
    }

    private Cash cash(MapSqlParameterSource args) {
        var dated = jdbc.query("""
                SELECT p.payment_date AS day, sum(p.amount) AS received,
                       sum(coalesce(a.applied,0)) AS allocated_today,
                       sum(greatest(p.amount-coalesce(a.applied,0),0)) AS unapplied_today
                FROM payments p
                LEFT JOIN LATERAL (
                  SELECT sum(allocated_amount) AS applied FROM sales_ar_payment_totals WHERE payment_id=p.id
                ) a ON true
                WHERE p.status='RECORDED' AND p.payment_date BETWEEN :start AND :end
                  AND (CAST(:customer AS uuid) IS NULL OR p.customer_id=:customer)
                GROUP BY p.payment_date ORDER BY 1
                """, args, (row, index) -> new CashDay(row.getObject("day", LocalDate.class),
                row.getBigDecimal("received"), row.getBigDecimal("allocated_today"), row.getBigDecimal("unapplied_today")));
        var received = dated.stream().map(CashDay::received).reduce(BigDecimal.ZERO, BigDecimal::add);
        var allocated = dated.stream().map(CashDay::allocated).reduce(BigDecimal.ZERO, BigDecimal::add);
        var unapplied = dated.stream().map(CashDay::unapplied).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Cash(received, allocated, unapplied,
                received.signum() == 0 ? null : SalesIntelligence.pct(allocated, received), dated);
    }

    private Choices choices() {
        return new Choices(
                jdbc.queryForList("SELECT id,name AS label FROM warehouses ORDER BY name,id", Map.of()),
                jdbc.queryForList("SELECT id,concat(sku,' · ',name) AS label FROM products ORDER BY name,id", Map.of()),
                jdbc.queryForList("SELECT id,name AS label FROM customers ORDER BY name,id", Map.of()));
    }

    public record Report(LocalDate from, LocalDate to, LocalDate asOf, SalesIntelligence.Report sales,
                         Inventory inventory, Procurement procurement, List<Map<String,Object>> delivery,
                         Receivables receivables, Cash cash, CreditStatus credit,
                         Choices choices) {}
    public record Inventory(Map<String,Object> valuation, List<Map<String,Object>> quantities, List<Map<String,Object>> health,
                     List<Map<String,Object>> stockAlerts, List<Map<String,Object>> movements,
                     List<Map<String,Object>> slowMoving) {}
    public record Procurement(List<Map<String,Object>> receipts, List<Map<String,Object>> commitments,
                       List<Map<String,Object>> siteReceivingAuthority, List<Map<String,Object>> suppliers) {}
    public record Receivables(BigDecimal outstanding, BigDecimal overdue, BigDecimal overduePercent,
                       Map<String,BigDecimal> aging, List<OpenInvoice> invoices, int invoiceCount,
                       List<CustomerBalance> customers, List<CustomerBalance> warehouses,
                       Map<LocalDate,BigDecimal> upcoming, List<CustomerBalance> overdueCustomers) {}
    record Site(UUID id, String name) {}
    public record CreditStatus(CreditExposureService.Exposure account, BigDecimal utilization) {}
    public record Cash(BigDecimal received, BigDecimal allocated, BigDecimal unapplied, BigDecimal allocationPercent,
                List<CashDay> days) {}
    record CashDay(LocalDate day, BigDecimal received, BigDecimal allocated, BigDecimal unapplied) {}
    public record CustomerBalance(UUID id, String name, BigDecimal outstanding) {}
    record Choices(List<Map<String,Object>> warehouses, List<Map<String,Object>> products, List<Map<String,Object>> customers) {}
}
