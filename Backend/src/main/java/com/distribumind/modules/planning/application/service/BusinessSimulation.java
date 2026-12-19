package com.distribumind.modules.planning.application.service;

import com.distribumind.modules.finance.application.service.FinancialModels;
import com.distribumind.modules.optimization.OptimizationModel.Eoq;
import com.distribumind.modules.optimization.OptimizationModel.Status;
import com.distribumind.modules.optimization.OptimizationService;
import com.distribumind.modules.planning.presentation.dto.ForecastDtos;
import com.distribumind.modules.planning.presentation.dto.ScenarioDtos.Metric;
import com.distribumind.modules.planning.presentation.dto.SimulationDtos.*;
import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class BusinessSimulation {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final Set<String> SALES = Set.of("quantity", "demandChange", "price", "priceChange", "discount",
            "unitCost", "costChange", "variableCost", "fixedCost");
    private static final Set<String> INVENTORY = Set.of("demand", "demandChange", "available", "days", "purchaseQty",
            "unitCost", "costChange", "orderCost", "holdingCost", "leadDays", "price", "discount");
    private static final Set<String> FINANCE = Set.of("amount", "discount", "rate", "collectionDays");
    private final ScenarioCalculator scenarios;
    private final ForecastService forecasts;
    private final OptimizationService optimization;
    private final FinancialModels financial;
    private final JdbcTemplate jdbc;

    public BusinessSimulation(ScenarioCalculator scenarios, ForecastService forecasts, OptimizationService optimization,
                              FinancialModels financial, JdbcTemplate jdbc) {
        this.scenarios = scenarios;
        this.forecasts = forecasts;
        this.optimization = optimization;
        this.financial = financial;
        this.jdbc = jdbc;
    }

    public Result calculate(Request request) {
        require(request != null && request.mode() != null && request.origin() != null
                && request.origin().source() != null && request.objective() != null
                && request.objective().direction() != null && request.objective().metric() != null,
                "Choose a scenario area, baseline and objective.");
        var mode = request.mode();
        var origin = request.origin();
        var baseline = new LinkedHashMap<>(validated(mode, request.baseline(), true));
        var warnings = new ArrayList<String>();
        var evidence = new LinkedHashMap<String, Object>();
        String unit = prepareBaseline(mode, origin, baseline, evidence, warnings);
        var original = evaluate(mode, baseline, origin.from(), unit, null);
        var objective = request.objective();
        require(original.containsKey(objective.metric()), "Select an objective supported in this area.");
        var alternatives = request.alternatives();
        require(alternatives != null && !alternatives.isEmpty() && alternatives.size() <= 5,
                "Enter one to five alternative scenarios.");
        var names = new java.util.HashSet<String>();
        var output = new ArrayList<Alternative>();
        var ranks = new ArrayList<Rank>();
        for (var alternative : alternatives) {
            require(alternative != null && alternative.name() != null && !alternative.name().isBlank()
                    && alternative.name().strip().length() <= 80 && names.add(alternative.name().strip()),
                    "Each alternative needs a distinct name of up to 80 characters.");
            var values = apply(mode, baseline, validated(mode, alternative.values(), false));
            var proposed = evaluate(mode, values, origin.from(), unit, original.get("Gross contribution"));
            if (mode == Mode.FINANCE) {
                proposed.put("Break-even early discount", earlyDiscount(baseline, values, origin.from()));
            }
            var metrics = original.keySet().stream().map(key -> ScenarioCalculator.metric(key, unitFor(key, unit),
                    original.get(key), proposed.get(key))).toList();
            output.add(new Alternative(alternative.name().strip(), metrics));
            var value = proposed.get(objective.metric());
            var old = original.get(objective.metric());
            int delta = value == null || old == null ? 0 : value.compareTo(old);
            if (objective.direction() == Direction.MINIMIZE) delta = -delta;
            ranks.add(new Rank(alternative.name().strip(), value, value == null || old == null ? "UNAVAILABLE"
                    : delta > 0 ? "FAVORABLE" : delta == 0 ? "UNCHANGED" : "UNFAVORABLE"));
        }
        Comparator<BigDecimal> rankOrder = objective.direction() == Direction.MAXIMIZE
                ? Comparator.reverseOrder() : Comparator.naturalOrder();
        ranks.sort(Comparator.comparing(Rank::value, Comparator.nullsLast(rankOrder)));
        if (original.values().stream().anyMatch(java.util.Objects::isNull)
                || output.stream().flatMap(a -> a.metrics().stream()).anyMatch(m -> m.proposedValue() == null)) {
            warnings.add("Unavailable values indicate missing assumptions, a zero denominator, or a target with no feasible finite quantity.");
        }
        var grid = grid(request, baseline, unit, original.get("Gross contribution"));
        return new Result(mode, origin, unit, evidence, output, objective, ranks, grid, formulas(mode), warnings);
    }

    private String prepareBaseline(Mode mode, Origin origin, Map<String, BigDecimal> base, Map<String, Object> evidence,
                                   List<String> warnings) {
        evidence.put("source", origin.source());
        switch (origin.source()) {
            case MANUAL -> {
                require(origin.productId() == null && origin.warehouseId() == null, "Manual baselines do not select ERP records.");
                return "units";
            }
            case RECORDED_SALES -> {
                require(mode == Mode.SALES && origin.productId() != null && origin.from() != null && origin.to() != null
                        && !origin.to().isBefore(origin.from()) && ChronoUnit.DAYS.between(origin.from(), origin.to()) < 367,
                        "Choose a product and an ordered sales period of up to 367 days.");
                require(!base.containsKey("quantity") && !base.containsKey("price") && !base.containsKey("discount")
                        && !base.containsKey("unitCost"), "Recorded sales supplies baseline quantity, effective price and known COGS.");
                var recorded = scenarios.salesSnapshot(new ScenarioCalculator.Period(origin.from(), origin.to()),
                        origin.productId(), origin.warehouseId());
                var quantity = ScenarioCalculator.decimal(recorded.get("units"));
                base.put("quantity", quantity);
                var revenue = ScenarioCalculator.decimal(recorded.get("revenue"));
                base.put("price", divide(revenue, quantity));
                var cost = ScenarioCalculator.recordedCost(recorded);
                if (cost != null) base.put("unitCost", divide(cost, quantity));
                evidence.put("baselineRevenue", revenue);
                evidence.put("baselineCOGS", cost);
                evidence.put("linesWithoutCost", recorded.get("lines_without_cost"));
                warnings.add("Issued invoice lines establish baseline net revenue and fulfilment cost. Tax, return credits and delivery allocations are excluded.");
                return "units";
            }
            case FORECAST -> {
                require(mode == Mode.INVENTORY && origin.productId() != null && origin.warehouseId() != null
                        && origin.from() != null && origin.to() != null && origin.frequency() != null && origin.horizon() != null,
                        "Choose one product, one warehouse, the forecast history and horizon.");
                require(!base.containsKey("demand") && !base.containsKey("available") && !base.containsKey("days"),
                        "The forecast supplies baseline demand, period and eligible available stock.");
                return importForecast(origin, base, evidence, warnings);
            }
        }
        throw new IllegalStateException("Unknown baseline source");
    }

    private String importForecast(Origin origin, Map<String, BigDecimal> base, Map<String, Object> evidence,
                                  List<String> warnings) {
        var forecast = forecasts.forecast(new ForecastDtos.Request(origin.productId(), origin.warehouseId(),
                origin.from(), origin.to(), origin.frequency(), origin.horizon(), null, null, null, null));
        var result = forecast.result();
        require(result.path("total").isNumber() && !"INSUFFICIENT_DATA".equals(result.path("status").asText()),
                "Forecast history is insufficient for a scenario baseline.");
        base.put("demand", result.path("total").decimalValue());
        base.put("days", BigDecimal.valueOf(origin.horizon()));
        if (!result.path("inventoryPlan").isMissingNode() && !result.path("inventoryPlan").isNull()
                && forecast.inventory().available() != null
                && origin.to().equals(forecast.stockAsOf().minusDays(1))) {
            base.put("available", forecast.inventory().available());
        }
        if (!base.containsKey("unitCost")) {
            jdbc.query("""
                    SELECT known_value / NULLIF(quantity,0) FROM stock_balances
                    WHERE product_id=? AND warehouse_id=? AND valuation_state='KNOWN'
                    """, (row, index) -> row.getBigDecimal(1), origin.productId(), origin.warehouseId()).stream()
                    .filter(java.util.Objects::nonNull).findFirst().ifPresent(cost -> base.put("unitCost", cost));
        }
        evidence.put("target", forecast.target());
        evidence.put("status", result.path("status").asText());
        evidence.put("confidence", result.path("confidence").asText());
        evidence.put("model", result.path("selectedModel").asText());
        evidence.put("dataQuality", forecast.quality());
        evidence.put("openDemand", forecast.commitments().openDemand());
        evidence.put("authorizedIncoming", forecast.commitments().authorizedIncoming());
        evidence.put("stockAsOf", forecast.stockAsOf().toString());
        var points = result.path("forecast");
        if (!points.isEmpty()) {
            evidence.put("forecastFrom", points.get(0).path("date").asText());
            evidence.put("forecastTo", points.get(points.size()-1).path("date").asText());
        }
        warnings.addAll(forecast.limitations());
        result.path("confidenceReasons").forEach(reason -> warnings.add(reason.asText()));
        warnings.add("Demand changes are hypothetical and use a uniform daily rate. Open commitments and incoming supply are context only.");
        return forecast.product().unit();
    }

    private Map<String, BigDecimal> evaluate(Mode mode, Map<String, BigDecimal> values, LocalDate date, String unit,
                                            BigDecimal target) {
        return switch (mode) {
            case SALES -> sales(values, target);
            case INVENTORY -> inventory(values, unit);
            case FINANCE -> finance(values, date);
        };
    }

    private static Map<String, BigDecimal> sales(Map<String, BigDecimal> v, BigDecimal target) {
        var quantity = required(v, "quantity");
        var effective = discounted(required(v, "price"), v.getOrDefault("discount", ZERO));
        var cost = v.get("unitCost");
        var variable = v.get("variableCost");
        var fixed = v.get("fixedCost");
        var revenue = quantity.multiply(effective);
        var cogs = multiply(quantity, cost);
        var unitContribution = subtract(effective, cost);
        var contribution = multiply(quantity, unitContribution);
        var operatingUnit = subtract(unitContribution, variable);
        var operating = subtract(multiply(quantity, operatingUnit), fixed);
        var out = new LinkedHashMap<String, BigDecimal>();
        out.put("Units sold", quantity);
        out.put("Effective unit price", effective);
        out.put("Revenue", revenue);
        out.put("COGS", cogs);
        out.put("Gross contribution", contribution);
        out.put("Contribution margin", revenue.signum() == 0 ? null : multiply(divide(contribution, revenue), HUNDRED));
        out.put("Unit contribution", unitContribution);
        out.put("Variable operating costs", multiply(quantity, variable));
        out.put("Fixed operating costs", fixed);
        out.put("Break-even quantity", operatingUnit == null || operatingUnit.signum() <= 0 ? null : threshold(fixed, operatingUnit));
        out.put("Quantity to preserve contribution", threshold(target == null ? contribution : target, unitContribution));
        out.put("Additional units versus scenario", positive(subtract(
                threshold(target == null ? contribution : target, unitContribution), quantity)));
        out.put("Scenario operating profit", operating);
        return out;
    }

    private Map<String, BigDecimal> inventory(Map<String, BigDecimal> v, String unit) {
        var demand = required(v, "demand");
        var days = required(v, "days");
        var available = v.get("available");
        var cost = v.get("unitCost");
        var purchase = v.get("purchaseQty");
        var daily = divide(demand, days);
        var lead = v.get("leadDays");
        var out = new LinkedHashMap<String, BigDecimal>();
        out.put("Demand quantity", demand);
        out.put("Annualized demand", ForecastService.annualize(demand, days));
        out.put("Available stock", available);
        out.put("Coverage days", divide(available, daily));
        out.put("Projected shortage", positive(subtract(demand, available)));
        out.put("Expected remaining stock", positive(subtract(available, demand)));
        out.put("Horizon replenishment estimate", positive(subtract(demand, available)));
        out.put("Lead-time demand", multiply(daily, lead));
        out.put("Lead-time shortage", positive(subtract(multiply(daily, lead), available)));
        out.put("Purchase quantity", purchase);
        out.put("Purchase spend", multiply(purchase, cost));
        out.put("Available stock at unit cost", multiply(available, cost));
        out.put("Demand-value revenue", multiply(demand, discounted(v.get("price"), v.getOrDefault("discount", ZERO))));
        out.put("Demand-value contribution", subtract(out.get("Demand-value revenue"), multiply(demand, cost)));
        var order = v.get("orderCost");
        var holding = v.get("holdingCost");
        BigDecimal eoq = null;
        BigDecimal annualCost = null;
        if (demand.signum() > 0 && order != null && holding != null && order.signum() > 0 && holding.signum() > 0) {
            var model = optimization.solveEoq(new Eoq(ForecastService.annualize(demand, days), order, holding,
                    false, purchase != null && purchase.signum() > 0 ? purchase : null), unit, "EGP");
            if (model.status() == Status.OPTIMAL) {
                eoq = model.assignments().get(0).quantity();
                annualCost = model.objective();
            }
        }
        out.put("EOQ order quantity", eoq);
        out.put("EOQ annual relevant cost", annualCost);
        return out;
    }

    private Map<String, BigDecimal> finance(Map<String, BigDecimal> v, LocalDate date) {
        require(date != null && date.getYear() >= 1900 && date.getYear() <= 2200, "Enter a valuation date.");
        int day = required(v, "collectionDays").intValueExact();
        var amount = required(v, "amount");
        var discount = v.getOrDefault("discount", ZERO);
        var rate = required(v, "rate");
        var collection = date.plusDays(day);
        var present = financial.calculate(new FinancialModels.Request(FinancialModels.Mode.PRESENT_VALUE,
                FinancialModels.Basis.NOMINAL, FinancialModels.Timing.DATED, rate, date,
                List.of(new FinancialModels.Entry("Collection", discounted(amount, discount), collection, null))));
        var out = new LinkedHashMap<String, BigDecimal>();
        out.put("Nominal collection", present.nominalTotal());
        out.put("Present value", present.equivalentTotal());
        out.put("Collection days", BigDecimal.valueOf(day));
        out.put("Break-even early discount", null);
        return out;
    }

    private BigDecimal earlyDiscount(Map<String, BigDecimal> base, Map<String, BigDecimal> proposed, LocalDate date) {
        var normal = base.get("collectionDays");
        var early = proposed.get("collectionDays");
        var discount = proposed.getOrDefault("discount", ZERO);
        if (early.compareTo(normal) >= 0 || base.get("amount").signum() <= 0
                || base.get("amount").compareTo(proposed.get("amount")) != 0
                || base.get("rate").compareTo(proposed.get("rate")) != 0
                || base.getOrDefault("discount", ZERO).signum() != 0 || discount.compareTo(new BigDecimal("99.99")) > 0) {
            return null;
        }
        return financial.early(new FinancialModels.EarlyRequest(FinancialModels.Basis.NOMINAL, base.get("amount"),
                discount, base.get("rate"), date, date.plusDays(early.longValueExact()),
                date.plusDays(normal.longValueExact()))).breakEvenDiscountPercent();
    }

    private Grid grid(Request request, Map<String, BigDecimal> baseline, String unit, BigDecimal target) {
        var spec = request.sensitivity();
        if (spec == null) return null;
        require(request.mode() == Mode.SALES && spec.alternative() >= 0 && spec.alternative() < request.alternatives().size(),
                "Choose a sales alternative for sensitivity analysis.");
        var xs = axis(spec.x());
        var ys = spec.y() == null ? java.util.Collections.<BigDecimal>singletonList(null) : axis(spec.y());
        require(spec.y() == null || !spec.x().field().equals(spec.y().field()), "Choose distinct sensitivity axes.");
        var original = request.alternatives().get(spec.alternative()).values();
        var cells = new ArrayList<Cell>();
        for (var y : ys) {
            for (var x : xs) {
                var variant = new LinkedHashMap<>(original);
                variant.put(spec.x().field(), x);
                if (spec.y() != null) variant.put(spec.y().field(), y);
                if (variant.containsKey("price")) variant.remove("priceChange");
                if (variant.containsKey("quantity")) variant.remove("demandChange");
                if (variant.containsKey("unitCost")) variant.remove("costChange");
                var value = sales(apply(Mode.SALES, baseline, variant), target).get(request.objective().metric());
                cells.add(new Cell(x, y, ScenarioCalculator.metric("value", unit, null, value).proposedValue()));
            }
        }
        return new Grid(spec.x().field(), spec.y() == null ? null : spec.y().field(), cells);
    }

    private static List<BigDecimal> axis(Axis axis) {
        require(axis != null && axis.field() != null && Set.of("price", "quantity", "unitCost", "discount").contains(axis.field())
                && axis.values() != null && !axis.values().isEmpty() && axis.values().size() <= 7,
                "Choose a sales input and one to seven sensitivity values.");
        for (var value : axis.values()) validateValue(axis.field(), value);
        require(axis.values().stream().map(BigDecimal::stripTrailingZeros).distinct().count() == axis.values().size(),
                "Sensitivity values must be distinct.");
        return axis.values();
    }

    private static Map<String, BigDecimal> apply(Mode mode, Map<String, BigDecimal> base, Map<String, BigDecimal> changes) {
        var merged = new LinkedHashMap<>(base);
        merged.putAll(changes);
        relative(base, changes, merged, mode == Mode.SALES ? "quantity" : "demand", "demandChange");
        relative(base, changes, merged, "price", "priceChange");
        relative(base, changes, merged, "unitCost", "costChange");
        return merged;
    }

    private static void relative(Map<String, BigDecimal> base, Map<String, BigDecimal> changes,
                                 Map<String, BigDecimal> merged, String field, String change) {
        if (!changes.containsKey(change)) return;
        require(!changes.containsKey(field) && base.containsKey(field),
                "Enter a relative or absolute " + field + " change. Relative changes need a known baseline.");
        merged.put(field, base.get(field).multiply(BigDecimal.ONE.add(changes.get(change).movePointLeft(2))));
    }

    private static Map<String, BigDecimal> validated(Mode mode, Map<String, BigDecimal> values, boolean baseline) {
        var keys = switch (mode) { case SALES -> SALES; case INVENTORY -> INVENTORY; case FINANCE -> FINANCE; };
        require(values != null && keys.containsAll(values.keySet()), "Assumptions must match the selected area.");
        values.forEach((key, value) -> {
            require(!baseline || !key.endsWith("Change"), "Baseline assumptions use absolute values.");
            require(baseline || !Set.of("available", "days").contains(key), "Alternatives share the baseline stock and horizon.");
            validateValue(key, value);
        });
        return values;
    }

    private static void validateValue(String key, BigDecimal value) {
        require(value != null && value.stripTrailingZeros().scale() <= 4, key + " requires a number with up to four decimals.");
        var min = key.endsWith("Change") ? BigDecimal.valueOf(-100) : ZERO;
        var max = switch (key) {
            case "discount" -> HUNDRED;
            case "rate", "demandChange", "priceChange", "costChange" -> BigDecimal.valueOf(1000);
            case "leadDays", "days", "collectionDays" -> BigDecimal.valueOf(3650);
            default -> BigDecimal.valueOf(1_000_000_000);
        };
        require(value.compareTo(min) >= 0 && value.compareTo(max) <= 0, key + " is outside the supported range.");
        if (Set.of("days", "leadDays", "collectionDays").contains(key)) {
            require(value.stripTrailingZeros().scale() <= 0 && (!key.equals("days") || value.signum() > 0),
                    "Enter a valid whole number for " + key + ".");
        }
    }

    private static BigDecimal required(Map<String, BigDecimal> values, String key) {
        var value = values.get(key);
        require(value != null, "Enter " + key + " for the baseline or scenario.");
        return value;
    }

    private static BigDecimal threshold(BigDecimal goal, BigDecimal perUnit) {
        if (goal == null || perUnit == null) return null;
        if (goal.signum() <= 0) return ZERO;
        return perUnit.signum() <= 0 ? null : goal.divide(perUnit, 0, RoundingMode.CEILING);
    }

    private static BigDecimal multiply(BigDecimal a, BigDecimal b) {
        return a == null || b == null ? null : a.multiply(b);
    }

    private static BigDecimal subtract(BigDecimal a, BigDecimal b) {
        return a == null || b == null ? null : a.subtract(b);
    }

    private static BigDecimal divide(BigDecimal a, BigDecimal b) {
        return a == null || b == null || b.signum() == 0 ? null : a.divide(b, 16, RoundingMode.HALF_UP);
    }

    private static BigDecimal positive(BigDecimal value) { return value == null ? null : value.max(ZERO); }

    private static BigDecimal discounted(BigDecimal price, BigDecimal percent) {
        return multiply(price, BigDecimal.ONE.subtract(percent.movePointLeft(2)));
    }

    private static String unitFor(String metric, String unit) {
        if (metric.endsWith(" days")) return "days";
        if (metric.endsWith("margin") || metric.equals("Break-even early discount")) return "%";
        if (metric.equals("Effective unit price") || metric.equals("Unit contribution")) return "EGP/" + unit;
        return metric.matches(".*(?:quantity|stock|shortage|demand|estimate|Units sold|scenario|contribution)$")
                && !Set.of("Gross contribution", "Demand-value contribution").contains(metric) ? unit : "EGP";
    }

    private static List<String> formulas(Mode mode) {
        return switch (mode) {
            case SALES -> List.of("Effective price = price × (1 − discount ÷ 100). Revenue = quantity × effective price.",
                    "COGS = units × product unit cost. Gross contribution = revenue − COGS. Margin = contribution ÷ revenue.",
                    "Operating profit = gross contribution − variable operating costs − fixed costs. Taxes and other unentered costs are excluded.",
                    "Break-even units = ceil(fixed costs ÷ unit operating contribution). Contribution-preserving units = ceil(baseline contribution ÷ proposed contribution per unit).");
            case INVENTORY -> List.of("Uniform daily demand = horizon demand ÷ days. Coverage = available stock ÷ daily demand.",
                    "Horizon shortage and replenishment = max(0, demand − available stock). Lead-time demand = daily demand × lead days.",
                    "Purchase spend = quantity × unit cost. Available stock value is estimated at the specified or recorded unit cost.",
                    "Demand-value sales assume all modeled demand can be served. EOQ uses the shared solver and 365-day annualized demand.");
            case FINANCE -> List.of("Nominal collection = amount × (1 − discount ÷ 100).",
                    "Present value = nominal collection ÷ (1 + effective annual rate)^(days ÷ 365). Compare timing and rate hypotheses separately from nominal collection.");
        };
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new ConflictException(message);
    }
}
