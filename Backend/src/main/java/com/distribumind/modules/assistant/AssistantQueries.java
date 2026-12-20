package com.distribumind.modules.assistant;

import static com.distribumind.modules.assistant.AssistantQuestion.Intent.*;
import static com.distribumind.modules.optimization.OptimizationModel.*;

import com.distribumind.modules.analytics.application.service.BusinessIntelligence;
import com.distribumind.modules.analytics.application.service.BusinessIntelligence.Section;
import com.distribumind.modules.analytics.application.service.DashboardService;
import com.distribumind.modules.analytics.application.service.ProfitabilityService;
import com.distribumind.modules.assistant.AssistantService.Metric;
import com.distribumind.modules.finance.application.service.FinancialModels;
import com.distribumind.modules.optimization.OptimizationService;
import com.distribumind.modules.planning.application.service.PlanningService;
import com.distribumind.modules.planning.application.service.BusinessSimulation;
import com.distribumind.modules.planning.application.service.ScenarioCalculator;
import com.distribumind.modules.planning.application.service.ScenarioService;
import com.distribumind.modules.planning.presentation.dto.ForecastDtos;
import com.distribumind.modules.planning.presentation.dto.SimulationDtos.*;
import com.distribumind.modules.planning.presentation.dto.SimulationDtos.Result;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class AssistantQueries {
    private static final String EGP = "EGP";
    private static final String COUNT = "count";
    private static final String DECIMAL = "(-?\\d[\\d,]*(?:\\.\\d+)?)";
    private static final Pattern AMOUNT = Pattern.compile("(?:egp|جنيه|amount\\s*[:=])\\s*" + DECIMAL);
    private static final Pattern TIME = Pattern.compile(DECIMAL + "\\s*(years?|months?|سنة|سنوات|شهر|أشهر)");
    private static final Pattern RATE = Pattern.compile(DECIMAL + "\\s*[%٪]");
    private static final Pattern COST = Pattern.compile("(?:cost|تكلفة)\\s*[:=]\\s*(?:egp\\s*)?" + DECIMAL);
    private static final Set<AssistantQuestion.Intent> FINANCIAL = Set.of(SALES, PRODUCTS, CUSTOMERS, PROFITABILITY,
            RECEIVABLES, CASH, PRODUCT_CONTRIBUTION, SALES_ORDER, INVOICE, DELIVERY_PLAN, OPEN_ORDERS, STOCK_MOVEMENTS,
            SUPPLIER, CUSTOMER_CREDITS, LINE_PROFITABILITY);
    private final JdbcTemplate jdbc;
    private final DashboardService dashboard;
    private final BusinessIntelligence intelligence;
    private final FinancialModels models;
    private final OptimizationService optimization;
    private final PlanningService planning;
    private final ScenarioService scenarios;
    private final ScenarioCalculator whatIf;
    private final AssistantRecords records;
    private final AssistantDecisionSupport decisions;
    private final ProfitabilityService profitability;
    private final BusinessSimulation simulation;
    private final ObjectMapper json;

    AssistantQueries(JdbcTemplate jdbc, DashboardService dashboard, BusinessIntelligence intelligence,
                     FinancialModels models, OptimizationService optimization, PlanningService planning,
                     ScenarioService scenarios, ScenarioCalculator whatIf, AssistantRecords records, AssistantDecisionSupport decisions,
                     ProfitabilityService profitability, BusinessSimulation simulation, ObjectMapper json) {
        this.jdbc = jdbc;
        this.dashboard = dashboard;
        this.intelligence = intelligence;
        this.models = models;
        this.optimization = optimization;
        this.planning = planning;
        this.scenarios = scenarios;
        this.whatIf = whatIf;
        this.records = records;
        this.decisions = decisions;
        this.profitability = profitability;
        this.simulation = simulation;
        this.json = json;
    }

    static boolean financial(AssistantQuestion q) { return FINANCIAL.contains(q.intent()); }
    static boolean protectedFacts(AssistantQuestion q) {
        return financial(q) || Set.of(INVENTORY, STOCK_ALERTS, PROCUREMENT, DELIVERY, PURCHASE_ORDER).contains(q.intent());
    }
    static boolean managerOnly(AssistantQuestion q) {
        return Set.of(WHAT_IF, DEMAND_HISTORY, FORECAST, FORECAST_SCAN, FORECAST_FOLLOWUP, EMBEDDED_OPTIMIZATION, PROCUREMENT_OPTIMIZATION).contains(q.intent());
    }

    record Context(LocalDate from, LocalDate to, List<Metric> metrics, String source, String scope, String limitation,
                   AssistantAnalysis analysis, String followUp) {
        Context(LocalDate from, LocalDate to, List<Metric> metrics, String source, String scope, String limitation) {
            this(from, to, metrics, source, scope, limitation, null, null);
        }
    }

    Context scopedQuery(AssistantQuestion q, UUID actor) {
        if (!Set.of("warehouse", "product").containsAll(q.filters().keySet())) {
            return empty(q, "Use an authorized warehouse and product code.");
        }
        var siteCode = q.filters().get("warehouse");
        var sites = jdbc.queryForList("""
                SELECT DISTINCT w.id FROM current_warehouse_assignments a JOIN warehouses w ON w.id=a.warehouse_id
                WHERE a.user_id=? AND w.active AND w.operational_active
                  AND (CAST(? AS text) IS NULL OR lower(w.code)=?) ORDER BY w.id
                """, UUID.class, actor, siteCode, siteCode);
        if (sites.isEmpty()) return empty(q, "Record or scope unavailable.");
        UUID product = find(q.filters().get("product"), "products", "sku");
        if (q.intent()==FORECAST || q.intent()==FORECAST_SCAN) {
            if (sites.size()!=1) return empty(q, "Choose a single authorized warehouse code.");
            return decisions.forecast(q, product, sites.get(0), q.intent()==FORECAST_SCAN);
        }
        var metrics = new ArrayList<Metric>();
        // Constrain facts in SQL before aggregating, including all-site requests.
        for (UUID site : sites) {
            if (q.intent()==PROCUREMENT) {
                var orders = jdbc.queryForObject("""
                        SELECT count(DISTINCT p.purchase_order_id) FROM receiving_plans p
                        JOIN receiving_allocation_balances b ON b.plan_id=p.id
                        JOIN purchase_order_items i ON i.id=b.order_item_id
                        WHERE p.state='ACTIVE' AND b.remaining>0 AND b.warehouse_id=?
                          AND (CAST(? AS uuid) IS NULL OR i.product_id=?)
                          AND EXISTS (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=b.warehouse_id)
                        """, Long.class, site, product, product, actor);
                add(metrics, "Open authorized receiving orders", orders, COUNT);
            } else if (q.intent()==STOCK_MOVEMENTS) {
                var movements = jdbc.queryForObject("""
                        SELECT count(*) FROM stock_movements m WHERE m.warehouse_id=?
                          AND (CAST(? AS uuid) IS NULL OR m.product_id=?)
                          AND m.created_at >= (?::date AT TIME ZONE 'Africa/Cairo')
                          AND m.created_at < ((?::date+1) AT TIME ZONE 'Africa/Cairo')
                          AND EXISTS (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=m.warehouse_id)
                        """, Long.class, site, product, product, q.from(), q.to(), actor);
                add(metrics, "Recorded stock movements", movements, COUNT);
            } else {
                var rows = jdbc.queryForList("""
                        SELECT status,count(*) AS positions FROM inventory_stock_health h
                        WHERE h.warehouse_id=? AND (CAST(? AS uuid) IS NULL OR h.product_id=?)
                        AND EXISTS (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=h.warehouse_id)
                        GROUP BY status ORDER BY status
                        """, site, product, product, actor);
                rows.forEach(row -> add(metrics, row.get("status").toString(), number(row.get("positions")), COUNT));
                if (product!=null) jdbc.queryForList("""
                        SELECT available,unit FROM inventory_stock_health h WHERE h.warehouse_id=? AND h.product_id=?
                          AND EXISTS (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=h.warehouse_id)
                        """, site, product, actor).forEach(row -> add(metrics, "Available stock", number(row.get("available")), row.get("unit").toString()));
            }
        }
        return new Context(q.from(),q.to(),metrics,"Authorized warehouse records",
                "Current assigned operational warehouses","Only authorized site evidence is included; recommendations are advisory.");
    }

    Context query(AssistantQuestion q, boolean enterprise, boolean manager) {
        if ((financial(q) && !enterprise) || (managerOnly(q) && !manager)) {
            return empty(q, "Your assigned role does not grant access to this business data.");
        }
        if (q.intent() == UNSUPPORTED) return empty(q, q.language().equals("ar")
                ? "أقدر أقرأ البيانات المصرّح بها وأشرح الحسابات. اسأل عن المبيعات أو المخزون أو التوقعات."
                : "I can read authorized ERP reports and run advisory calculations. Try a supported question about sales, stock or forecasting.");
        if (enterprise && !q.text().toLowerCase(java.util.Locale.ROOT).startsWith("solve procurement ") && !q.text().toLowerCase(java.util.Locale.ROOT).startsWith("solve resource ") && !q.text().toLowerCase(java.util.Locale.ROOT).startsWith("solve risk ")) q = records.resolve(q);
        var filters = q.filters();
        if (!filters.isEmpty() && !supportedFilters(q.intent()).containsAll(filters.keySet())) {
            return empty(q, "One or more filters do not apply to this question. Select a supported report and try again.");
        }
        if (!enterprise && filters.containsKey("product")) {
            return empty(q, "Product-specific answers require a business oversight role.");
        }
        UUID warehouse = find(filters.get("warehouse"), "warehouses", "code");
        UUID product = find(filters.get("product"), "products", "sku");
        UUID customer = find(filters.get("customer"), "customers", "code");
        if (Set.of(SALES_ORDER, INVOICE, PURCHASE_ORDER, DELIVERY_PLAN).contains(q.intent())) return records.lookup(q);
        if (q.intent() == OPEN_ORDERS) return records.outstanding(q, warehouse, customer);
        if (q.intent() == CUSTOMER_CREDITS) return records.credits(q, customer);
        if (q.intent() == FORECAST || q.intent() == FORECAST_SCAN) return decisions.forecast(q, product, warehouse, q.intent() == FORECAST_SCAN);
        if (q.intent() == OPTIMIZATION) return decisions.optimization(q);
        if (q.intent() == EMBEDDED_OPTIMIZATION) return decisions.distribution(q,product);
        if (q.intent() == PROCUREMENT_OPTIMIZATION) return decisions.procurement(q,product);
        if (q.intent() == LINE_PROFITABILITY) {
            var report = profitability.report(q.from(), q.to());
            return new Context(q.from(), q.to(), List.of(new Metric("Recorded invoice-line sales", report.invoicedSales(), EGP),
                    new Metric("Recorded line COGS", report.costOfGoods(), EGP),
                    new Metric("Recorded line contribution", report.grossProfit(), EGP),
                    new Metric("Lines without cost", report.linesWithoutCost(), COUNT),
                    new Metric("Header-line sales difference", report.headerLineDifference(), EGP)),
                    "Invoice-line profitability", "Company scope", "Line coverage differs from issued header sales. Amounts exclude operating expenses.",
                    new AssistantAnalysis("FINANCE","RECORDED LINE COVERAGE","/profitability",List.of(),List.of(),List.of()),null);
        }
        String scope = filters.isEmpty() ? "Company scope" : filters.entrySet().stream()
                .sorted(Map.Entry.comparingByKey()).map(entry -> entry.getKey() + " " + entry.getValue()).collect(java.util.stream.Collectors.joining(", "));
        var rows = new ArrayList<Metric>();
        String source;
        String limitation;
        switch (q.intent()) {
            case SALES, PRODUCTS, CUSTOMERS, PROFITABILITY, PRODUCT_CONTRIBUTION -> {
                var sales = report(Section.SALES, q, warehouse, product, customer).sales();
                var totals = sales.current();
                add(rows, "Net invoiced sales", totals.net(), EGP);
                add(rows, "Posted credit notes", totals.credits(), EGP);
                if (q.intent() == SALES && AssistantQuestion.has(q.text(), "compare", "قارن")) {
                    var previousTo = q.from().withDayOfMonth(1).minusDays(1);
                    var previous = intelligence.section(Section.SALES, previousTo.withDayOfMonth(1), previousTo,
                            warehouse, product, customer).sales().current();
                    add(rows, "Previous calendar month net invoiced sales", previous.net(), EGP);
                    add(rows, "Difference from previous calendar month", totals.net().subtract(previous.net()), EGP);
                } else if (q.intent() == PRODUCT_CONTRIBUTION) {
                    sales.products().stream().filter(rank -> rank.amounts().contribution() != null)
                            .sorted(java.util.Comparator.comparing((com.distribumind.modules.analytics.application.service.SalesIntelligence.Rank rank)
                                    -> rank.amounts().contribution()).reversed()).limit(5)
                            .forEach(rank -> add(rows, rank.name(), rank.amounts().contribution(), EGP));
                } else if (q.intent() == PRODUCTS || q.intent() == CUSTOMERS) {
                    (q.intent() == PRODUCTS ? sales.products() : sales.customers()).stream().limit(5)
                            .forEach(rank -> add(rows, rank.name(), rank.amounts().net(), EGP));
                } else {
                    add(rows, "Recorded COGS", totals.cost(), EGP);
                    add(rows, "Gross contribution", totals.contribution(), EGP);
                    add(rows, "Gross contribution margin", totals.margin(), "percent");
                    add(rows, "Entries missing cost evidence", totals.missingCost(), COUNT);
                }
                source = "BI sales and profitability";
                limitation = "Period amounts use issued invoices and posted credit notes. Gross contribution excludes operating expenses."
                        + (sales.unattributedProducts() ? " Some credits lack product attribution." : "");
            }
            case RECEIVABLES, CASH -> {
                var report = report(Section.RECEIVABLES, q, warehouse, null, customer);
                var ar = report.receivables();
                if (q.intent() == CASH) {
                    add(rows, "Recorded receipts", report.cash().received(), EGP);
                    add(rows, "Currently allocated", report.cash().allocated(), EGP);
                    add(rows, "Currently unapplied", report.cash().unapplied(), EGP);
                } else {
                    add(rows, "Outstanding receivables", ar.outstanding(), EGP);
                    add(rows, "Overdue receivables", ar.overdue(), EGP);
                    ar.aging().forEach((bucket, value) -> add(rows, "Aging " + bucket, value, EGP));
                    if (report.credit() != null) {
                        add(rows, "Credit exposure across all warehouses", report.credit().account().exposure(), EGP);
                        add(rows, "Available credit", report.credit().account().remainingCredit(), EGP);
                    }
                    if (warehouse == null && customer == null && AssistantQuestion.has(q.text(), "highest", "top", "أعلى", "أكبر")) {
                        // Only the overdue portion belongs in an overdue ranking.
                        ar.overdueCustomers().stream().limit(3).forEach(row -> add(rows, row.name(), row.outstanding(), EGP));
                    }
                }
                source = "BI receivables and settlement records";
                limitation = q.intent() == CASH ? "Payment dates define the receipt period. Allocations reflect the current state."
                        : "Current balances as of " + report.asOf() + " in Cairo. Includes recorded payments, reversals and credits. Collections and receivables are distinct.";
            }
            case INVENTORY, STOCK_ALERTS, STOCK_MOVEMENTS -> {
                if (!enterprise) {
                    if (product != null) return empty(q, "Product-specific stock figures require a business oversight role.");
                    var d = dashboard.summarize(q.from(), q.to(), warehouse);
                    add(rows, "Low-stock positions", d.lowStockItems(), COUNT);
                    add(rows, "Active warehouses", d.activeWarehouses(), COUNT);
                } else {
                    var inventory = report(Section.INVENTORY, q, warehouse, product, null).inventory();
                    if (q.intent() == STOCK_MOVEMENTS) {
                        add(rows, "Inbound stock movements", sum(inventory.movements(), "inbound"), COUNT);
                        add(rows, "Outbound stock movements", sum(inventory.movements(), "outbound"), COUNT);
                    } else if (q.intent() == STOCK_ALERTS) {
                        if (inventory.health().isEmpty()) return empty(q, "No authorized stock balances match this selection.");
                        for (String state : List.of("OUT_OF_STOCK", "LOW_STOCK", "FULLY_RESERVED", "NO_THRESHOLD")) {
                            var matches = inventory.health().stream().filter(row -> state.equals(row.get("status"))).toList();
                            add(rows, state.replace('_', ' '), sum(matches, "balances"), COUNT);
                        }
                        inventory.stockAlerts().stream().limit(5).forEach(row ->
                                add(rows, row.get("product_name") + " · " + row.get("sku") + " · " + row.get("warehouse_name") + " · " + row.get("status"), number(row.get("available")), row.get("unit").toString()));
                    } else {
                        inventory.quantities().stream().limit(2).forEach(row -> {
                            for (String field : List.of("physical", "reserved", "available")) {
                                add(rows, field + " stock", number(row.get(field)), row.get("unit").toString());
                            }
                        });
                        add(rows, "Recorded carrying value", number(inventory.valuation().get("carrying_value")), EGP);
                        add(rows, "Positions missing valuation", number(inventory.valuation().get("missing_value")), COUNT);
                        if (product != null) {
                            intelligence.availability(warehouse, product).forEach(row -> add(rows,
                                    row.get("warehouse_name").toString() + " · available", number(row.get("available")), row.get("unit").toString()));
                        }
                    }
                }
                source = "Inventory balances and stock health";
                limitation = "Current sellable balances. Stock held outside sellable custody is excluded. Missing carrying values remain unavailable.";
            }
            case PROCUREMENT, SUPPLIER -> {
                if (enterprise) {
                    var procurement = report(Section.PROCUREMENT, q, warehouse, product, null).procurement();
                    String supplier = filters.get("supplier");
                    UUID supplierId = records.supplier(supplier);
                    if (supplierId == null) {
                        add(rows, "Net accepted receipt value", sum(procurement.receipts(), "received_value"), EGP);
                        procurement.siteReceivingAuthority().stream().limit(3).forEach(row ->
                                add(rows, "Remaining authorized receiving · " + row.get("unit"), number(row.get("remaining")), row.get("unit").toString()));
                    }
                    procurement.commitments().stream().filter(row -> supplierId == null || supplierId.equals(row.get("id"))).limit(4)
                            .forEach(row -> add(rows, row.get("supplier") + " · open commitment", number(row.get("commitment")), EGP));
                    procurement.suppliers().stream().filter(row -> supplierId == null || supplierId.equals(row.get("id"))).limit(4)
                            .forEach(row -> add(rows, row.get("supplier") + " · accepted receipt value", number(row.get("received_value")), EGP));
                } else {
                    if (product != null) return empty(q, "Product-specific procurement figures require a business oversight role.");
                    var d = dashboard.summarize(q.from(), q.to(), warehouse);
                    add(rows, "Open purchase orders", d.openPurchaseOrders(), COUNT);
                    add(rows, "Goods receipts in period", d.goodsReceiptsInPeriod(), COUNT);
                }
                source = "Purchasing and posted receipts";
                limitation = "Approved open purchase commitments are distinct from payable balances and cash outflows.";
            }
            case DELIVERY, DASHBOARD -> {
                var d = dashboard.summarize(q.from(), q.to(), warehouse);
                if (q.intent() == DASHBOARD) {
                    add(rows, "Invoiced sales before credits", d.invoicedSales(), EGP);
                    add(rows, "Issued invoices", d.issuedInvoicesInPeriod(), COUNT);
                    add(rows, "Low-stock positions", d.lowStockItems(), COUNT);
                    add(rows, "Open purchase orders", d.openPurchaseOrders(), COUNT);
                    add(rows, "Recorded goods receipts", d.goodsReceiptsInPeriod(), COUNT);
                }
                add(rows, "Delivered stops in completed plans", d.deliveredStopsInPeriod(), COUNT);
                add(rows, "On-time delivery rate", d.onTimeDeliveryPercent(), "percent");
                if (q.intent() == DELIVERY && enterprise) {
                    var deliveries = report(Section.DELIVERY, q, warehouse, null, null).delivery();
                    add(rows, "Outstanding stops by planned date", sum(deliveries, "outstanding"), COUNT);
                    add(rows, "Failed stops by planned date", sum(deliveries, "failed"), COUNT);
                }
                source = "Executive dashboard and verified delivery records";
                limitation = "Period activity uses stored ERP records. Stock and open order indicators show the current state.";
            }
            case VALUE -> { return value(q); }
            case EARLY_PAYMENT -> { return early(q); }
            case TRANSPORT -> { return transport(q); }
            case WHAT_IF -> { return scenario(q, product, warehouse); }
            case DEMAND_HISTORY -> {
                var history = planning.demandPlan(q.from(), q.to(), 30, null);
                add(rows, "Stock positions with recorded issues", history.stream().filter(row -> row.totalDemand().signum() > 0).count(), COUNT);
                add(rows, "Stock positions with invoiced units", history.stream().filter(row -> row.actualInvoicedUnits().signum() > 0).count(), COUNT);
                source = "Historical inventory issues and invoiced quantities";
                limitation = "Recorded stock issues are a demand proxy. Ask for a product forecast to use Demand Forecasting V2.";
            }
            default -> { return empty(q, "No supported business query matched. Ask about sales, stock, receivables, delivery or an advisory calculation."); }
        }
        return new Context(q.from(), q.to(), rows.stream().limit(12).toList(), source, scope, limitation);
    }

    private Context value(AssistantQuestion q) {
        var period = TIME.matcher(q.text().replaceAll("\\bsix(?=\\s+months?\\b)", "6")
                .replace("ستة أشهر", "6 أشهر").replace("ستة شهور", "6 أشهر"));
        if (!period.find()) return empty(q, "Enter an explicit duration in months or years.");
        var years = decimal(period.group(1));
        if (AssistantQuestion.has(period.group(2), "month", "شهر", "أشهر")) {
            years = years.divide(BigDecimal.valueOf(12), 8, java.math.RoundingMode.HALF_UP).stripTrailingZeros();
        }
        var amount = field(AMOUNT, q.text(), "Enter the collection amount after EGP.");
        var rate = field(RATE, q.text(), "Enter the annual effective rate with a percent sign.");
        var cost = COST.matcher(q.text());
        var entries = new ArrayList<FinancialModels.Entry>();
        entries.add(new FinancialModels.Entry("Collection", amount, null, years));
        boolean contribution = cost.find();
        if (contribution) entries.add(new FinancialModels.Entry("Cost today", decimal(cost.group(1)).abs().negate(), null, BigDecimal.ZERO));
        var result = models.calculate(new FinancialModels.Request(
                contribution ? FinancialModels.Mode.CONTRIBUTION : FinancialModels.Mode.PRESENT_VALUE,
                FinancialModels.Basis.NOMINAL, FinancialModels.Timing.FRACTIONAL, rate, null, entries));
        var values = new ArrayList<Metric>();
        add(values, "Future collection", amount, EGP);
        add(values, "Collection present value", result.values().get(0).equivalent(), EGP);
        add(values, "Annual effective rate", rate, "percent");
        add(values, "Collection horizon", years, "years");
        if (contribution) {
            add(values, "Nominal contribution", result.nominalTotal(), EGP);
            add(values, "Discounted economic contribution", result.equivalentTotal(), EGP);
        }
        return calculated(q, values, "Financial Intelligence · effective annual compounding",
                "Hypothetical nominal amounts. The discount rate and collection horizon come from your question.");
    }

    private Context early(AssistantQuestion q) {
        var dates = Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b").matcher(q.text()).results()
                .map(value -> LocalDate.parse(value.group())).toList();
        var rates = RATE.matcher(q.text()).results().map(value -> decimal(value.group(1))).toList();
        if (dates.size() != 3 || rates.size() != 2) {
            return empty(q, "Enter invoice amount in EGP, then discount % and annual rate %, followed by valuation, early and normal dates in ISO format.");
        }
        var value = models.early(new FinancialModels.EarlyRequest(FinancialModels.Basis.NOMINAL,
                field(AMOUNT, q.text(), "Enter the invoice amount after EGP."), rates.get(0), rates.get(1), dates.get(0), dates.get(1), dates.get(2)));
        return new Context(dates.get(0), dates.get(2), List.of(new Metric("Early collection PV", value.earlyPresentValue(), EGP),
                new Metric("Normal collection PV", value.normalPresentValue(), EGP), new Metric("Early collection benefit", value.benefit(), EGP),
                new Metric("Break-even discount", value.breakEvenDiscountPercent(), "percent"),
                new Metric("Implied annual financing cost", value.impliedAnnualPercent(), "percent")), "Financial Intelligence · ACT/365F",
                "Hypothetical scenario", "Assumes payment on the specified dates. Positive benefit favors early collection.");
    }

    private Context transport(AssistantQuestion q) {
        if (!AssistantQuestion.has(q.text(), "demo", "reference", "illustrative", "تجريبي", "مثال")) {
            return decisions.optimization(q);
        }
        var allocation = new Allocation(List.of(new Supply("Cairo", bd(200)), new Supply("Giza", bd(400)),
                new Supply("Alexandria", bd(1000))), List.of(new Demand("Hub", bd(500))),
                List.of(new Route("Cairo", "Cairo", "Hub", bd(5)), new Route("Giza", "Giza", "Hub", bd(7)),
                        new Route("Alexandria", "Alexandria", "Hub", bd(12))), true);
        var result = optimization.solve(new Scenario(Type.TRANSPORTATION, "units", EGP, null, allocation, null,
                Map.of("Cairo", bd(0), "Giza", bd(0), "Alexandria", bd(500))));
        if (result.status() != Status.OPTIMAL || result.comparison() == null) {
            return empty(q, "The transportation solver did not verify an optimum and baseline for this request.");
        }
        var metrics = new ArrayList<>(List.of(new Metric("Optimal transportation cost", result.objective(), EGP),
                new Metric("Feasible baseline cost", result.comparison().baselineObjective(), EGP),
                new Metric("Verified savings", result.comparison().improvement(), EGP)));
        result.assignments().forEach(row -> add(metrics, row.name() + " shipment", row.quantity(), "units"));
        return new Context(q.from(), q.to(), metrics, "Decision Intelligence · verified transportation solver",
                "Synthetic reference inputs", "Advisory allocation.",
                new AssistantAnalysis("OPTIMIZATION", result.status().name(), "/operations-research",
                    List.of("Minimize total shipment quantity multiplied by route cost. Supplies are upper bounds and destination demand must be met exactly."),
                    List.of(), result.constraints().stream().map(row -> new AssistantAnalysis.Row(row.name(),
                        row.activity().toPlainString(), "Slack " + row.slack())).toList()), q.text());
    }

    private Context scenario(AssistantQuestion q, UUID product, UUID warehouse) {
        if (AssistantQuestion.has(q.text(), "demand increase", "demand decrease", "demand-change", "supplier costs increase",
                "supplier costs decrease", "supplier-cost-change")) return demandScenario(q, product, warehouse);
        if (AssistantQuestion.has(q.text(), "preserve contribution", "preserve current contribution", "maintain contribution",
                "تحافظ على المساهمة", "الحفاظ على المساهمة") || q.text().contains("price-change:")
                || AssistantQuestion.has(q.text(), "selling price", "سعر البيع") && RATE.matcher(q.text()).find()) {
            if (product == null) return empty(q, "Choose the product using product:SKU and optionally warehouse:CODE.");
            var changes = new java.util.LinkedHashMap<String, BigDecimal>();
            if (q.text().contains("new-price:")) changes.put("price", assumption(q, "new-price"));
            else changes.put("priceChange", percent(q, "price-change"));
            if (q.text().contains("volume-change:")) changes.put("demandChange", assumption(q, "volume-change"));
            var origin = new Origin(Source.RECORDED_SALES, product, warehouse, q.from(), q.to(), null, null);
            var result = simulation.calculate(new Request(Mode.SALES, origin, Map.of(),
                    List.of(new Assumptions("Entered price change", changes)), new Objective("Gross contribution", Direction.MAXIMIZE), null));
            return simulationAnswer(q, result);
        }
        if (AssistantQuestion.has(q.text(), "new-price:", "volume-change:", "selling price", "سعر البيع", "purchasing costs", "new-unit-cost:")) {
            if (product == null) return empty(q, "Choose the product using product:SKU.");
            var inputs = new java.util.LinkedHashMap<String, Object>();
            inputs.put("productId", product.toString());
            ScenarioCalculator.Type type;
            if (AssistantQuestion.has(q.text(), "purchasing costs", "new-unit-cost:")) {
                if (warehouse == null) return empty(q, "Specify warehouse:CODE and baseline-qty, baseline-unit-cost, new-qty and new-unit-cost.");
                type = ScenarioCalculator.Type.LARGER_PURCHASE;
                inputs.put("warehouseId", warehouse.toString());
                inputs.put("baselineQty", assumption(q, "baseline-qty"));
                inputs.put("baselineUnitCost", assumption(q, "baseline-unit-cost"));
                inputs.put("newQty", assumption(q, "new-qty"));
                inputs.put("newUnitCost", assumption(q, "new-unit-cost"));
            } else {
                if (warehouse != null) return empty(q, "The existing price-change calculation uses a product baseline across warehouses. Remove warehouse:CODE.");
                type = ScenarioCalculator.Type.PRICE_CHANGE;
                inputs.put("newUnitPrice", assumption(q, "new-price"));
                inputs.put("volumeChangePercent", assumption(q, "volume-change"));
            }
            var result = whatIf.calculate(type, new ScenarioCalculator.Period(q.from(), q.to()), inputs);
            var metrics = new ArrayList<Metric>();
            result.metrics().forEach(metric -> {
                add(metrics, "Baseline · " + metric.name(), metric.baselineValue(), metric.unit());
                add(metrics, "Proposed · " + metric.name(), metric.proposedValue(), metric.unit());
            });
            return new Context(q.from(), q.to(), metrics, "What-If · " + type, "Hypothetical scenario",
                    "The existing calculator uses your explicit assumptions.",
                    new AssistantAnalysis("WHAT_IF","HYPOTHETICAL","/what-if",
                            java.util.stream.Stream.concat(result.assumptions().stream(),result.limitations().stream()).toList(),List.of(),List.of()),null);
        }
        if (!q.filters().isEmpty()) return empty(q, "Saved What-If results use their recorded input scope. Remove the filters or supply a price or purchase scenario.");
        var latest = scenarios.latestCalculatedForCurrentUser();
        if (latest.isEmpty()) return empty(q, "No calculated What-If scenario owned by your account is available.");
        var scenario = latest.get();
        if (ScenarioService.SIMULATION.equals(scenario.scenarioType())) {
            return simulationAnswer(q, json.convertValue(scenario.baselineSnapshot(), Result.class));
        }
        var period = ScenarioCalculator.period(scenario.baselinePeriod());
        var metrics = new ArrayList<Metric>();
        scenario.metrics().stream().limit(6).forEach(metric -> {
            add(metrics, "Baseline · " + metric.name(), metric.baselineValue(), metric.unit());
            add(metrics, "Proposed · " + metric.name(), metric.proposedValue(), metric.unit());
        });
        return new Context(period.from(), period.to(), metrics, "What-If · latest calculated scenario owned by this account",
                "Hypothetical scenario", "Proposed results use assumptions saved with the scenario.");
    }

    private Context demandScenario(AssistantQuestion q, UUID product, UUID warehouse) {
        if (product == null || warehouse == null) {
            return empty(q, "Specify product:SKU and warehouse:CODE for the 30-day inventory scenario.");
        }
        boolean cost = AssistantQuestion.has(q.text(), "supplier cost", "supplier-cost-change");
        var end = LocalDate.now(ZoneId.of("Africa/Cairo")).minusDays(1);
        var origin = new Origin(Source.FORECAST, product, warehouse, end.minusDays(89), end,
                ForecastDtos.Frequency.DAILY, 30);
        var base = new java.util.LinkedHashMap<String, BigDecimal>();
        if (q.text().contains("purchase-qty:")) base.put("purchaseQty", assumption(q, "purchase-qty"));
        if (q.text().contains("baseline-unit-cost:")) base.put("unitCost", assumption(q, "baseline-unit-cost"));
        if (cost && !base.containsKey("purchaseQty")) {
            return empty(q, "Enter purchase-qty:UNITS. If recorded stock cost is unavailable, include baseline-unit-cost:EGP.");
        }
        var changes = Map.of(cost ? "costChange" : "demandChange", percent(q, cost ? "supplier-cost-change" : "demand-change"));
        var result = simulation.calculate(new Request(Mode.INVENTORY, origin, base,
                List.of(new Assumptions("Entered inventory change", changes)),
                new Objective(cost ? "Purchase spend" : "Coverage days", cost ? Direction.MINIMIZE : Direction.MAXIMIZE), null));
        return simulationAnswer(q, result);
    }

    private static BigDecimal percent(AssistantQuestion q, String field) {
        if (q.text().contains(field + ":")) return assumption(q, field);
        var value = field(RATE, q.text(), "Enter " + field + ":PERCENT, such as -10 or 20.");
        return AssistantQuestion.has(q.text(), "decreas", "reduc", "خفض", "انخفاض") ? value.abs().negate() : value;
    }

    private static Context simulationAnswer(AssistantQuestion q, Result result) {
        var metrics = new ArrayList<Metric>();
        var rows = new ArrayList<AssistantAnalysis.Row>();
        var notes = new ArrayList<String>();
        if (result.evidence().containsKey("confidence")) {
            notes.add("Source forecast: " + result.evidence().get("status") + " · " + result.evidence().get("confidence"));
        }
        var selected = result.alternatives().get(0);
        if (q.text().contains("highest contribution")) {
            selected = result.alternatives().stream().filter(option -> option.metrics().stream().anyMatch(metric ->
                            metric.name().equals("Gross contribution") && metric.proposedValue() != null))
                    .max(java.util.Comparator.comparing(option -> option.metrics().stream()
                            .filter(metric -> metric.name().equals("Gross contribution")).findFirst().orElseThrow().proposedValue()))
                    .orElse(null);
            if (selected == null) return empty(q, "The latest saved comparison has no known gross contribution to rank.");
        }
        notes.add("Alternative: " + selected.name());
        notes.addAll(result.warnings().stream().limit(4).toList());
        selected.metrics().forEach(metric -> {
            rows.add(new AssistantAnalysis.Row(metric.name(), metric.proposedValue() == null ? "Unavailable"
                    : metric.proposedValue().stripTrailingZeros().toPlainString() + " " + metric.unit(),
                    metric.baselineValue() == null ? "Baseline unavailable" : "Baseline " + metric.baselineValue().stripTrailingZeros().toPlainString()));
            if (metrics.size() < 12 && Set.of("Revenue", "Gross contribution", "Quantity to preserve contribution",
                    "Additional units versus scenario", "Coverage days", "Hypothetical demand", "Demand quantity",
                    "Projected shortage", "Purchase spend", "Present value", "Nominal collection", "Available stock at unit cost")
                    .contains(metric.name())) add(metrics, metric.name(), metric.proposedValue(), metric.unit());
        });
        var from = result.origin().from() == null ? q.from() : result.origin().from();
        var to = result.origin().to() == null ? from : result.origin().to();
        return new Context(from, to, metrics, "What-If V2", "Hypothetical alternatives",
                "Scenario assumptions are separate from posted ERP results.",
                new AssistantAnalysis("WHAT_IF", "HYPOTHETICAL", "/what-if", notes, List.of(), rows), null);
    }

    private static BigDecimal assumption(AssistantQuestion q, String key) {
        return field(Pattern.compile("\\b" + key + "\\s*:\\s*" + DECIMAL), q.text(),
                "Enter an explicit " + key + ":VALUE assumption. Volume change is a percentage.");
    }

    private BusinessIntelligence.Report report(Section section, AssistantQuestion q, UUID site, UUID product, UUID customer) {
        return intelligence.section(section, q.from(), q.to(), site, product, customer);
    }

    private UUID find(String code, String table, String column) {
        if (code == null) return null;
        // Table and column are fixed by the three calls in query(). The request value is bound.
        var matches = jdbc.queryForList("SELECT id FROM " + table + " WHERE lower(" + column + ")=? LIMIT 2", UUID.class, code);
        if (matches.size() != 1) throw new IllegalArgumentException("The selected " + table + " code is unavailable.");
        return matches.get(0);
    }

    private static Set<String> supportedFilters(AssistantQuestion.Intent intent) {
        return switch (intent) {
            case SALES, PRODUCTS, CUSTOMERS, PROFITABILITY, PRODUCT_CONTRIBUTION -> Set.of("warehouse", "product", "customer");
            case RECEIVABLES -> Set.of("warehouse", "customer");
            case CASH -> Set.of("customer");
            case INVENTORY, STOCK_ALERTS, STOCK_MOVEMENTS, FORECAST, FORECAST_SCAN -> Set.of("warehouse", "product");
            case EMBEDDED_OPTIMIZATION, PROCUREMENT_OPTIMIZATION -> Set.of("product");
            case PROCUREMENT, SUPPLIER -> Set.of("warehouse", "product", "supplier");
            case SALES_ORDER -> Set.of("order");
            case INVOICE -> Set.of("invoice");
            case PURCHASE_ORDER -> Set.of("po");
            case DELIVERY_PLAN -> Set.of("plan");
            case OPEN_ORDERS -> Set.of("warehouse", "customer");
            case CUSTOMER_CREDITS -> Set.of("customer");
            case WHAT_IF -> Set.of("product", "warehouse");
            case DELIVERY, DASHBOARD -> Set.of("warehouse");
            default -> Set.of();
        };
    }

    private static BigDecimal field(Pattern format, String text, String error) {
        var matcher = format.matcher(text);
        if (!matcher.find()) throw new IllegalArgumentException(error);
        return decimal(matcher.group(1));
    }

    private static BigDecimal decimal(String value) { return new BigDecimal(value.replace(",", "")); }
    private static BigDecimal bd(int value) { return BigDecimal.valueOf(value); }
    private static Number number(Object value) { return (Number) value; }
    private static BigDecimal sum(List<Map<String, Object>> rows, String column) {
        return rows.stream().map(row -> new BigDecimal(row.get(column).toString())).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static void add(List<Metric> rows, String name, Number value, String unit) {
        rows.add(new Metric(name.length() > 100 ? name.substring(0, 100) : name, value, unit));
    }

    private static Context calculated(AssistantQuestion q, List<Metric> rows, String source, String limitation) {
        return new Context(q.from(), q.to(), rows, source, "Hypothetical scenario", limitation);
    }

    static Context empty(AssistantQuestion q, String limitation) {
        return new Context(q.from(), q.to(), List.of(), "", "", limitation);
    }
}
