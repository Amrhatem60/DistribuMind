package com.distribumind.modules.analytics.application.service;

import com.distribumind.modules.analytics.application.service.BusinessIntelligence.Section;
import com.distribumind.modules.analytics.presentation.dto.ManagementDashboardDtos.*;
import com.distribumind.modules.delivery.application.service.DeliveryPlanService;
import com.distribumind.modules.delivery.infrastructure.persistence.DeliveryPlanRepository.DashboardCounts;
import com.distribumind.modules.planning.application.service.ScenarioService;
import com.distribumind.modules.procurement.application.service.PurchaseOrderService;
import com.distribumind.modules.sales.application.service.SalesOrderService;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ManagementDashboard {
    static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");
    private static final String SITES = """
            (CAST(:site AS uuid) IS NULL OR scoped.warehouse_id=:site)
            AND (:allSites OR EXISTS(SELECT 1 FROM current_warehouse_assignments a
                WHERE a.user_id=:actor AND a.warehouse_id=scoped.warehouse_id))
            """;
    private final NamedParameterJdbcTemplate jdbc;
    private final WarehouseAccess access;
    private final BusinessIntelligence intelligence;
    private final PurchaseOrderService purchaseOrders;
    private final SalesOrderService salesOrders;
    private final DeliveryPlanService plans;
    private final ScenarioService scenarios;
    private final ObjectMapper json;

    public ManagementDashboard(NamedParameterJdbcTemplate jdbc, WarehouseAccess access, BusinessIntelligence intelligence,
                               PurchaseOrderService purchaseOrders, SalesOrderService salesOrders, DeliveryPlanService plans,
                               ScenarioService scenarios, ObjectMapper json) {
        this.jdbc = jdbc;
        this.access = access;
        this.intelligence = intelligence;
        this.purchaseOrders = purchaseOrders;
        this.salesOrders = salesOrders;
        this.plans = plans;
        this.scenarios = scenarios;
        this.json = json;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Report report(LocalDate from, LocalDate to, UUID site) {
        if (from == null || to == null || from.getYear() < 1901 || to.getYear() > 2200
                || to.isBefore(from) || ChronoUnit.DAYS.between(from,to) > 366) {
            throw new IllegalArgumentException("Choose an ordered range of up to 367 days.");
        }
        var roles = new Roles(access.financialOversight(), access.hasRole("MANAGER"), access.hasRole("SUPER_ADMIN"),
                access.hasRole("ADMIN"), access.hasRole("PURCHASING"), access.hasRole("WAREHOUSE"), access.hasRole("SALES_REP"));
        var args = new MapSqlParameterSource().addValue("actor",access.actor()).addValue("site",site)
                .addValue("allSites",access.oversight()).addValue("rep",roles.rep()).addValue("from",from).addValue("to",to);
        var sites = sites(args);
        var selected = site == null ? null : sites.stream().filter(value -> value.id().equals(site)).findFirst()
                .orElseThrow(WarehouseAccess::missing);
        Sales sales = roles.executive() ? canvasSales(from,to,site) : null;
        Receivables ar = roles.executive() ? receivables(from,to,site) : null;
        Stock stock = roles.stock() ? stock(args, roles.executive(), site) : null;
        boolean commercial = roles.executive() || roles.warehouse() || roles.rep();
        Long openSales = commercial ? salesOrders.dashboardOpenCount(site) : null;
        var commitments = commercial ? salesOrders.dashboardCommitments(site) : null;
        Procurement procurement = roles.stock() ? procurement(args, roles, site) : null;
        DashboardCounts delivery = roles.executive() || roles.warehouse() ? plans.dashboardCounts(site,from,to) : null;
        List<Scenario> latest = (roles.manager() || roles.superAdmin()) && site == null ? recentScenarios() : null;
        String question = roles.manager() || roles.superAdmin()
                ? site == null ? "Summarize net invoiced sales for " + from + " to " + to
                    : "Summarize net invoiced sales for " + from + " to " + to + " warehouse:" + warehouseCode(site)
                : roles.admin() && site == null ? "Which stock positions are below reorder?" : null;
        var today = LocalDate.now(CAIRO);
        return new Report(from,to,today,Instant.now(),selected,sites,sales,ar,stock,openSales,commitments,procurement,delivery,latest,
                attention(today,selected,ar,stock,openSales,procurement,delivery),roles.manager() || roles.superAdmin() || roles.purchasing(),
                roles.manager() || roles.superAdmin() || roles.admin(),question);
    }

    private record Roles(boolean executive, boolean manager, boolean superAdmin, boolean admin, boolean purchasing,
                         boolean warehouse, boolean rep) {
        boolean stock() { return executive || admin || purchasing || warehouse; }
        boolean receiving() { return executive || purchasing || warehouse; }
    }

    private List<Site> sites(MapSqlParameterSource args) {
        return jdbc.query("""
                SELECT w.id,w.name FROM warehouses w
                WHERE :allSites
                    OR EXISTS(SELECT 1 FROM current_warehouse_assignments a WHERE a.warehouse_id=w.id AND a.user_id=:actor)
                    OR (:rep AND EXISTS(SELECT 1 FROM sales_orders o JOIN customers c ON c.id=o.customer_id
                                        WHERE o.warehouse_id=w.id AND c.sales_rep_id=:actor))
                ORDER BY w.name,w.id
                """, args,(row, index) -> new Site(row.getObject("id",UUID.class),row.getString("name")));
    }

    private String warehouseCode(UUID site) {
        return jdbc.queryForObject("SELECT code FROM warehouses WHERE id=:site",Map.of("site",site),String.class);
    }

    private Sales canvasSales(LocalDate from, LocalDate to, UUID site) {
        var data = intelligence.section(Section.SALES,from,to,site,null,null).sales();
        var current = data.current();
        var products = data.products().stream().filter(item -> item.id()!=null)
                .sorted(Comparator.comparing((SalesIntelligence.Rank row) -> row.amounts().billed()).reversed())
                .limit(5).map(ManagementDashboard::rank).toList();
        var customers = data.customers().stream().filter(item -> item.amounts().contribution()!=null)
                .sorted(Comparator.comparing((SalesIntelligence.Rank row) -> row.amounts().contribution()).reversed())
                .limit(5).map(ManagementDashboard::rank).toList();
        return new Sales(current.net(),data.growth(),current.contribution(),current.margin(),current.missingCost(),
                data.previousFrom(),data.previousTo(),data.previous().net(),data.daily(),products,customers,data.unattributedProducts());
    }

    private static Ranking rank(SalesIntelligence.Rank row) {
        return new Ranking(row.name(), row.amounts().billed(),row.amounts().contribution());
    }

    private Receivables receivables(LocalDate from, LocalDate to, UUID site) {
        var data = intelligence.section(Section.RECEIVABLES,from,to,site,null,null);
        var ar = data.receivables();
        var cash = data.cash();
        return new Receivables(ar.outstanding(),ar.overdue(),ar.aging(),cash == null ? null : cash.received(),
                cash == null ? null : cash.allocated(),cash == null ? null : cash.unapplied());
    }

    private Stock stock(MapSqlParameterSource args, boolean executive, UUID site) {
        var health = new LinkedHashMap<String,Long>();
        jdbc.query("SELECT status,count(*) AS balances FROM inventory_stock_health scoped WHERE " + SITES
                + " GROUP BY status ORDER BY status", args, row -> { health.put(row.getString("status"),row.getLong("balances")); });
        var alerts = jdbc.query("""
                SELECT sku,product_name,warehouse_name,status,unit,available
                FROM inventory_stock_health scoped
                WHERE status IN ('OUT_OF_STOCK','FULLY_RESERVED','LOW_STOCK','UNKNOWN') AND
                """ + SITES + """
                ORDER BY CASE status WHEN 'OUT_OF_STOCK' THEN 0 WHEN 'FULLY_RESERVED' THEN 1
                    WHEN 'LOW_STOCK' THEN 2 ELSE 3 END,available NULLS LAST,sku,warehouse_id LIMIT 6
                """,args,(row,index) -> new StockAlert(row.getString("sku"),row.getString("product_name"),
                row.getString("warehouse_name"),row.getString("status"),row.getString("unit"),row.getBigDecimal("available")));
        var quantities = jdbc.query("""
                SELECT unit,sum(quantity) AS physical,sum(reserved_qty) AS reserved,sum(available) AS available
                FROM inventory_stock_health scoped WHERE
                """ + SITES + " GROUP BY unit ORDER BY unit",args,(row,index) -> new Quantities(row.getString("unit"),
                row.getBigDecimal("physical"),row.getBigDecimal("reserved"),row.getBigDecimal("available")));
        var valuation = executive ? intelligence.inventoryValuation(site) : Map.<String,Object>of();
        var transit = executive ? transit(args) : null;
        Long legacyTransit = executive ? jdbc.queryForObject("""
                SELECT count(*) FROM stock_transfers
                WHERE status='IN_TRANSIT' AND b2_revision IS NULL AND (CAST(:site AS uuid) IS NULL
                   OR source_warehouse_id=:site OR destination_warehouse_id=:site)
                """,args,Long.class) : null;
        return new Stock(health,alerts,quantities,(BigDecimal)valuation.get("known_value"),
                (Long)valuation.get("missing_value"),transit,legacyTransit);
    }

    private List<Transit> transit(MapSqlParameterSource args) {
        return jdbc.query("""
                SELECT u.code,sum(c.remaining_quantity) AS transit,sum(least(coalesce(d.held,0),c.remaining_quantity)) AS held
                FROM transfer_custody c JOIN stock_transfer_items line ON line.id=c.line_id
                JOIN stock_transfers t ON t.id=line.transfer_id JOIN products p ON p.id=line.product_id
                JOIN units u ON u.id=p.unit_id
                LEFT JOIN LATERAL (SELECT sum(quantity) AS held FROM transfer_discrepancies discrepancy
                                   WHERE discrepancy.line_id=line.id AND NOT EXISTS (
                                     SELECT 1 FROM transfer_events e WHERE e.case_id=discrepancy.id AND e.kind='RESOLVE')) d ON true
                WHERE c.remaining_quantity>0 AND (CAST(:site AS uuid) IS NULL
                    OR t.source_warehouse_id=:site OR t.destination_warehouse_id=:site)
                GROUP BY u.code ORDER BY u.code
                """,args,(row,index) -> new Transit(row.getString("code"),row.getBigDecimal("transit"),row.getBigDecimal("held")));
    }

    private Procurement procurement(MapSqlParameterSource args, Roles roles, UUID site) {
        long open = purchaseOrders.dashboardOpenCount(site);
        if (!roles.receiving()) return new Procurement(open,null,null);
        var receivingScope = new MapSqlParameterSource(args.getValues()).addValue("allSites",roles.executive());
        Long posted = jdbc.queryForObject("""
                SELECT count(*) FROM goods_receipts scoped WHERE status='POSTED'
                AND received_date BETWEEN :from AND :to AND
                """ + SITES,receivingScope,Long.class);
        var authority = jdbc.query("""
                SELECT u.code,sum(scoped.quantity) AS authorized,sum(scoped.quantity-scoped.remaining) AS received,
                       sum(scoped.remaining) AS remaining
                FROM receiving_allocation_balances scoped
                JOIN receiving_plans plan ON plan.id=scoped.plan_id
                JOIN purchase_orders po ON po.id=plan.purchase_order_id
                JOIN purchase_order_items line ON line.id=scoped.order_item_id
                JOIN products p ON p.id=line.product_id JOIN units u ON u.id=p.unit_id
                WHERE plan.state='ACTIVE' AND po.status IN ('APPROVED','PARTIALLY_RECEIVED') AND
                """ + SITES + " GROUP BY u.code ORDER BY u.code",receivingScope,(row,index) -> new Authority(row.getString("code"),
                row.getBigDecimal("authorized"),row.getBigDecimal("received"),row.getBigDecimal("remaining")));
        return new Procurement(open,posted,authority);
    }

    private List<Scenario> recentScenarios() {
        return scenarios.recentCalculatedForCurrentUser().stream().map(scenario -> {
            var metric = scenario.metrics().stream().filter(row -> row.proposedValue()!=null).findFirst().orElse(null);
            if (ScenarioService.SIMULATION.equals(scenario.scenarioType())) {
                var evidence = json.valueToTree(scenario.baselineSnapshot());
                var first = evidence.path("ranking").path(0);
                String measure = evidence.path("objective").path("metric").asText();
                var row = evidence.path("alternatives").path(0).path("metrics");
                String unit = "";
                for (var candidate : row) if (measure.equals(candidate.path("name").asText())) unit = candidate.path("unit").asText();
                return new Scenario(scenario.name(),evidence.path("mode").asText(),scenario.snapshotAt(),measure,
                        first.path("value").isNumber() ? first.path("value").decimalValue() : null,unit);
            }
            return new Scenario(scenario.name(),scenario.scenarioType(),scenario.snapshotAt(),
                    metric == null ? null : metric.name(),metric == null ? null : metric.proposedValue(),
                    metric == null ? null : metric.unit());
        }).toList();
    }

    private static List<Recommendation> attention(LocalDate today, Site scope, Receivables ar, Stock stock, Long openSales,
                                                   Procurement procurement, DashboardCounts delivery) {
        String basis = "Current · " + today + " Cairo · " + (scope == null ? "authorized scope" : scope.name());
        var result = new ArrayList<Recommendation>();
        if (stock != null) {
            long empty = stock.health().getOrDefault("OUT_OF_STOCK",0L);
            if (empty>0) result.add(new Recommendation("ACT", "Review out-of-stock positions",
                    "The stock-health ledger records zero physical units. Only active monitored balances are included.",
                    empty,"positions",basis,"/inventory/stock-health"));
        }
        if (ar != null && ar.overdue().signum()>0) result.add(new Recommendation("ACT","Investigate overdue receivables",
                "Issued invoices still have balances after recorded settlements and are past the due date.",
                ar.overdue(),"EGP",basis,"/analytics/intelligence"));
        if (stock != null) {
            long low = stock.health().getOrDefault("LOW_STOCK",0L) + stock.health().getOrDefault("FULLY_RESERVED",0L);
            if (low>0) result.add(new Recommendation("REVIEW","Check low or fully reserved stock",
                    "Available units are at or below the reorder threshold, or all physical units are reserved.",
                    low,"positions",basis,"/inventory/stock-health"));
            if (stock.missingValue()!=null && stock.missingValue()>0) result.add(new Recommendation("REVIEW","Investigate unknown stock costs",
                    "Positive balances lack complete valuation. The current subtotal covers known costs.",
                    stock.missingValue(),"balances",basis,"/inventory"));
        }
        if (delivery != null && delivery.pending()>0) result.add(new Recommendation("REVIEW","Review pending delivery stops",
                "Stops remain pending on planned, assigned or dispatched plans. The count includes future planned dates.",
                delivery.pending(),"stops",basis,"/deliveries"));
        if (openSales != null && openSales>0) result.add(new Recommendation("MONITOR","Review open sales commitments",
                "Confirmed and partially fulfilled orders still require fulfilment.",
                openSales,"orders",basis,"/sales-orders"));
        if (procurement != null && procurement.openOrders()>0) result.add(new Recommendation("MONITOR","Review open purchase orders",
                "Submitted, approved and partially received orders are open. Only active approved allocations grant receiving authority.",
                procurement.openOrders(),"orders",basis,"/purchase-orders"));
        return List.copyOf(result);
    }
}
