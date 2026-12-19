package com.distribumind.modules.planning.application.service;

import com.distribumind.modules.finance.application.service.CreditExposureService;
import com.distribumind.modules.planning.presentation.dto.ScenarioDtos.Metric;
import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ScenarioCalculator {
    static final String VERSION = "1.0.0";
    private static final BigDecimal MAX_INPUT = new BigDecimal("1000000");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final JdbcTemplate jdbc;
    private final CreditExposureService credit;

    public ScenarioCalculator(JdbcTemplate jdbc, CreditExposureService credit) {
        this.jdbc = jdbc;
        this.credit = credit;
    }

    public enum Type {
        NEW_WAREHOUSE, PRICE_CHANGE, LARGER_PURCHASE, ADD_VEHICLES, INCREASE_CREDIT, CHANGE_SUPPLIER
    }

    public static Type type(String raw) {
        try { return Type.valueOf(raw); }
        catch (IllegalArgumentException cause) { throw new ConflictException("Select a supported scenario type"); }
    }

    public static Period period(String raw) {
        try {
            String[] dates = raw.split("/", -1);
            if (dates.length != 2) throw new IllegalArgumentException();
            LocalDate from = LocalDate.parse(dates[0]);
            LocalDate to = LocalDate.parse(dates[1]);
            if (to.isBefore(from)) throw new IllegalArgumentException();
            return new Period(from, to);
        } catch (java.time.DateTimeException | IllegalArgumentException cause) {
            throw new ConflictException("Use an ordered baseline period in YYYY-MM-DD/YYYY-MM-DD format");
        }
    }

    public Calculation calculate(Type type, Period period, Map<String, Object> inputs) {
        return switch (type) {
            case NEW_WAREHOUSE -> warehouse(period, inputs);
            case PRICE_CHANGE -> price(period, inputs);
            case LARGER_PURCHASE -> purchase(period, inputs);
            case ADD_VEHICLES -> fleet(period, inputs);
            case INCREASE_CREDIT -> credit(period, inputs);
            case CHANGE_SUPPLIER -> supplier(period, inputs);
        };
    }

    private Calculation warehouse(Period period, Map<String, Object> inputs) {
        requireFields(inputs, "setupCost", "monthlyRent", "months");
        BigDecimal setup = number(inputs, "setupCost");
        BigDecimal rent = number(inputs, "monthlyRent");
        BigDecimal months = whole(inputs, "months", 1, 120);
        var snapshot = jdbc.queryForMap("""
                SELECT COUNT(*) FILTER (WHERE status = 'POSTED') AS posted_receipts
                FROM goods_receipts WHERE received_date BETWEEN ? AND ?
                """, period.from(), period.to());
        return outcome(period, snapshot, List.of(
                metric("Incremental setup cost", "EGP", BigDecimal.ZERO, setup),
                metric("Incremental recurring rent", "EGP", BigDecimal.ZERO, rent.multiply(months)),
                metric("Incremental total site spend", "EGP", BigDecimal.ZERO, setup.add(rent.multiply(months)))),
                List.of("Rent applies for " + months.toPlainString() + " months. Existing site costs stay constant."),
                List.of("Delivery time, stock availability and contribution margin require additional inputs."));
    }

    private Calculation price(Period period, Map<String, Object> inputs) {
        requireFields(inputs, "productId", "newUnitPrice", "volumeChangePercent");
        BigDecimal price = number(inputs, "newUnitPrice");
        BigDecimal change = number(inputs, "volumeChangePercent", new BigDecimal("-100"), HUNDRED.multiply(BigDecimal.TEN));
        var snapshot = salesSnapshot(period, id(inputs, "productId"), null);
        BigDecimal sold = decimal(snapshot.get("units"));
        BigDecimal revenue = decimal(snapshot.get("revenue"));
        BigDecimal newVolume = sold.multiply(BigDecimal.ONE.add(change.movePointLeft(2)));
        BigDecimal newRevenue = price.multiply(newVolume);
        BigDecimal cost = recordedCost(snapshot);
        BigDecimal newCost = cost == null ? null : cost.multiply(newVolume).divide(sold, 8, RoundingMode.HALF_UP);
        return outcome(period, snapshot, List.of(
                metric("Unit volume", "units", sold, newVolume), metric("Invoiced revenue", "EGP", revenue, newRevenue),
                metric("Gross profit", "EGP", cost == null ? null : revenue.subtract(cost),
                        newCost == null ? null : newRevenue.subtract(newCost))),
                List.of("Volume change is supplied by the user. Unit fulfilment cost is held at the baseline average."),
                List.of("Amounts exclude tax, delivery allocations and return credits. Missing cost suppresses gross profit."));
    }

    Map<String, Object> salesSnapshot(Period period, UUID product, UUID site) {
        var snapshot = jdbc.queryForMap("""
                SELECT COALESCE(SUM(item.quantity), 0) AS units, COALESCE(SUM(item.line_total), 0) AS revenue,
                    SUM(CASE WHEN op.id IS NOT NULL THEN -op.carrying_value_delta * item.quantity / issued.quantity
                        ELSE ROUND(item.quantity * issued.unit_cost, 2) END) AS cost,
                    COUNT(*) FILTER (WHERE CASE WHEN op.id IS NOT NULL THEN op.carrying_value_delta IS NULL
                        ELSE issued.unit_cost IS NULL END) AS lines_without_cost
                FROM invoice_items item JOIN invoices invoice ON invoice.id = item.invoice_id
                LEFT JOIN sales_orders sale ON sale.id = invoice.sales_order_id
                LEFT JOIN fulfilment_items issued ON issued.id = item.fulfilment_item_id
                LEFT JOIN inventory_operations op ON op.id=issued.inventory_operation_id
                WHERE item.product_id = ? AND invoice.issue_date BETWEEN ? AND ?
                  AND (CAST(? AS uuid) IS NULL OR sale.warehouse_id = ?)
                  AND invoice.status IN ('ISSUED', 'UNPAID', 'PARTIALLY_PAID', 'PAID', 'OVERDUE')
                """, product, period.from(), period.to(), site, site);
        if (decimal(snapshot.get("units")).signum() == 0) {
            throw new ConflictException("The selected product has no issued sales in the baseline period");
        }
        return snapshot;
    }

    static BigDecimal recordedCost(Map<String, Object> snapshot) {
        return decimal(snapshot.get("lines_without_cost")).signum() == 0 ? decimal(snapshot.get("cost")) : null;
    }

    private Calculation purchase(Period period, Map<String, Object> inputs) {
        requireFields(inputs, "productId", "warehouseId", "baselineQty", "baselineUnitCost", "newQty", "newUnitCost");
        BigDecimal oldQty = number(inputs, "baselineQty");
        BigDecimal oldPrice = number(inputs, "baselineUnitCost");
        BigDecimal newQty = number(inputs, "newQty");
        BigDecimal newPrice = number(inputs, "newUnitCost");
        if (newQty.compareTo(oldQty) <= 0) throw new ConflictException("Proposed purchase quantity must exceed the baseline");
        UUID product = id(inputs, "productId");
        UUID warehouse = id(inputs, "warehouseId");
        var snapshot = jdbc.queryForList("""
                SELECT COALESCE(balance.quantity, 0) AS on_hand,
                    CASE WHEN balance.valuation_state='KNOWN' THEN balance.known_value END AS carrying_value,
                    COALESCE((SELECT SUM(item.accepted_quantity) FROM goods_receipt_items item
                        JOIN goods_receipts receipt ON receipt.id = item.goods_receipt_id
                        JOIN purchase_order_items line ON line.id = item.purchase_order_item_id
                        WHERE receipt.status = 'POSTED' AND receipt.warehouse_id = warehouse.id
                          AND line.product_id = product.id AND receipt.received_date BETWEEN ? AND ?), 0) AS received_units
                FROM products product CROSS JOIN warehouses warehouse LEFT JOIN stock_balances balance
                    ON balance.product_id = product.id AND balance.warehouse_id = warehouse.id
                WHERE product.id = ? AND warehouse.id = ?
                """, period.from(), period.to(), product, warehouse).stream().findFirst()
                .orElseThrow(() -> new ConflictException("Select an existing product and warehouse"));
        BigDecimal onHand = decimal(snapshot.get("on_hand"));
        BigDecimal opening = onHand.signum() == 0 ? BigDecimal.ZERO : decimal(snapshot.get("carrying_value"));
        BigDecimal oldSpend = oldQty.multiply(oldPrice);
        BigDecimal newSpend = newQty.multiply(newPrice);
        return outcome(period, snapshot, List.of(
                metric("Purchase spend", "EGP", oldSpend, newSpend),
                metric("Units after purchase", "units", onHand.add(oldQty), onHand.add(newQty)),
                metric("Post-purchase weighted average", "EGP/unit", divideStock(opening, oldSpend, onHand.add(oldQty)),
                        divideStock(opening, newSpend, onHand.add(newQty)))),
                List.of("Uses current stock at snapshot time. Baseline and proposed purchases use entered quantities and costs."),
                List.of("No sales or stock movements between snapshot and purchase are assumed. Shortage and overstock risk are unavailable."));
    }

    private Calculation fleet(Period period, Map<String, Object> inputs) {
        requireFields(inputs, "vehicleCount", "vehicleCapacityKg", "monthlyCostPerVehicle");
        BigDecimal count = whole(inputs, "vehicleCount", 1, 1000);
        BigDecimal capacity = number(inputs, "vehicleCapacityKg");
        BigDecimal cost = number(inputs, "monthlyCostPerVehicle");
        var snapshot = jdbc.queryForMap("""
                SELECT (SELECT COALESCE(SUM(capacity), 0) FROM vehicles
                    WHERE is_active AND lower(capacity_unit) = 'kg') AS registered_kg,
                    (SELECT COUNT(*) FROM delivery_stops stop JOIN delivery_plans plan ON plan.id = stop.plan_id
                    WHERE stop.status = 'DELIVERED' AND plan.status = 'COMPLETED'
                      AND plan.planned_date BETWEEN ? AND ?) AS delivered_stops
                """, period.from(), period.to());
        BigDecimal baseline = decimal(snapshot.get("registered_kg"));
        return outcome(period, snapshot, List.of(
                metric("Registered load capacity", "kg", baseline, baseline.add(count.multiply(capacity))),
                metric("Incremental monthly vehicle cost", "EGP/month", BigDecimal.ZERO, count.multiply(cost))),
                List.of("Adds identical vehicles with the stated capacity and monthly cost. Existing fleet is unchanged."),
                List.of("Registry capacity does not estimate on-time probability or completed stops."));
    }

    private Calculation credit(Period period, Map<String, Object> inputs) {
        requireFields(inputs, "customerId", "newCreditLimit", "additionalCreditSales");
        var current = credit.get(id(inputs, "customerId"), false);
        BigDecimal limit = number(inputs, "newCreditLimit");
        if (limit.compareTo(current.creditLimit()) < 0) throw new ConflictException("The proposed limit cannot be lower than the current limit");
        BigDecimal proposed = current.exposure().add(number(inputs, "additionalCreditSales"));
        return outcome(period, Map.of("outstanding", current.unpaidInvoices(), "commitments", current.uninvoicedCommitments()),
                List.of(metric("Credit limit", "EGP", current.creditLimit(), limit),
                        metric("Credit exposure", "EGP", current.exposure(), proposed),
                        metric("Remaining credit", "EGP", current.remainingCredit(), limit.subtract(proposed))),
                List.of("Credit exposure is current at snapshot time. Added deferred sales are assumed unpaid."),
                List.of("The period is recorded for context. Overdue risk and collection timing are unavailable."));
    }

    private Calculation supplier(Period period, Map<String, Object> inputs) {
        requireFields(inputs, "supplierId", "productId", "comparisonQty", "newUnitCost", "newLeadDays");
        BigDecimal quantity = number(inputs, "comparisonQty");
        BigDecimal cost = number(inputs, "newUnitCost");
        BigDecimal lead = whole(inputs, "newLeadDays", 0, 3650);
        var snapshot = jdbc.queryForMap("""
                SELECT COALESCE(SUM(item.accepted_quantity), 0) AS accepted,
                    COALESCE(SUM(item.accepted_quantity * line.unit_cost), 0) AS spend,
                    AVG(receipt.received_date - po.order_date) AS lead_days
                FROM goods_receipt_items item JOIN goods_receipts receipt ON receipt.id = item.goods_receipt_id
                JOIN purchase_order_items line ON line.id = item.purchase_order_item_id
                JOIN purchase_orders po ON po.id = receipt.purchase_order_id
                WHERE po.supplier_id = ? AND line.product_id = ? AND receipt.status = 'POSTED'
                  AND item.accepted_quantity > 0 AND receipt.received_date BETWEEN ? AND ?
                """, id(inputs, "supplierId"), id(inputs, "productId"), period.from(), period.to());
        BigDecimal accepted = decimal(snapshot.get("accepted"));
        if (accepted.signum() == 0) throw new ConflictException("No accepted receipts match this supplier and baseline period");
        BigDecimal historicalPrice = decimal(snapshot.get("spend")).divide(accepted, 8, RoundingMode.HALF_UP);
        return outcome(period, snapshot, List.of(
                metric("Unit purchasing cost", "EGP/unit", historicalPrice, cost),
                metric("Comparable purchase spend", "EGP", historicalPrice.multiply(quantity), cost.multiply(quantity)),
                metric("Receipt lead time", "days", decimal(snapshot.get("lead_days")), lead)),
                List.of("Both suppliers are compared at the stated quantity. Baseline lead time uses days from purchase order to receipt."),
                List.of("Freight, service reliability and quality effects are unavailable."));
    }

    private Calculation outcome(Period period, Map<String, Object> source, List<Metric> metrics,
                                List<String> assumptions, List<String> limitations) {
        Map<String, Object> snapshot = new LinkedHashMap<>(source);
        snapshot.put("from", period.from().toString());
        snapshot.put("to", period.to().toString());
        return new Calculation(snapshot, metrics, assumptions, limitations);
    }

    static Metric metric(String name, String unit, BigDecimal baseline, BigDecimal proposed) {
        baseline = fit(baseline);
        proposed = fit(proposed);
        BigDecimal delta = baseline == null || proposed == null ? null : fit(proposed.subtract(baseline));
        BigDecimal percentage = delta == null || baseline.signum() == 0 ? null
                : fit(delta.multiply(HUNDRED).divide(baseline.abs(), 4, RoundingMode.HALF_UP));
        return new Metric(name, baseline, proposed, delta, percentage, unit);
    }

    private static BigDecimal fit(BigDecimal value) {
        if (value == null) return null;
        BigDecimal rounded = value.setScale(4, RoundingMode.HALF_UP);
        if (rounded.precision() > 18) throw new ConflictException("Calculated results exceed the supported range");
        return rounded;
    }

    private BigDecimal divideStock(BigDecimal opening, BigDecimal spend, BigDecimal quantity) {
        return opening == null || quantity.signum() == 0 ? null : opening.add(spend).divide(quantity, 8, RoundingMode.HALF_UP);
    }

    private void requireFields(Map<String, Object> inputs, String... names) {
        if (!inputs.keySet().equals(Set.of(names))) throw new ConflictException("Scenario inputs must match the selected model");
    }

    private UUID id(Map<String, Object> inputs, String key) {
        try { return UUID.fromString(String.valueOf(inputs.get(key))); }
        catch (IllegalArgumentException cause) { throw new ConflictException(key + " must identify an ERP record"); }
    }

    private BigDecimal number(Map<String, Object> inputs, String key) {
        return number(inputs, key, BigDecimal.ZERO, MAX_INPUT);
    }

    private BigDecimal number(Map<String, Object> inputs, String key, BigDecimal min, BigDecimal max) {
        try {
            BigDecimal value = new BigDecimal(String.valueOf(inputs.get(key))).stripTrailingZeros();
            if (value.scale() > 4 || value.compareTo(min) < 0 || value.compareTo(max) > 0) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException cause) { throw new ConflictException(key + " is outside the supported numeric range"); }
    }

    private BigDecimal whole(Map<String, Object> inputs, String key, int min, int max) {
        BigDecimal value = number(inputs, key, BigDecimal.valueOf(min), BigDecimal.valueOf(max));
        if (value.scale() > 0) throw new ConflictException(key + " must be a whole number");
        return value;
    }

    static BigDecimal decimal(Object value) {
        return value == null ? null : new BigDecimal(value.toString());
    }

    public record Period(LocalDate from, LocalDate to) {}
    public record Calculation(Map<String, Object> snapshot, List<Metric> metrics, List<String> assumptions,
                              List<String> limitations) {}
}
