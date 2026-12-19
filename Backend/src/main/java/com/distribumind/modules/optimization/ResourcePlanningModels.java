package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static com.distribumind.modules.optimization.OptimizationModel.*;

public final class ResourcePlanningModels {
    private ResourcePlanningModels() {}

    public enum Objective { COST, CONTRIBUTION, COVERAGE }
    public enum Domain { CONTINUOUS, LOTS, INDIVISIBLE }
    public record Resource(String name, String unit, BigDecimal capacity) {}
    public record Activity(String name, String unit, Domain domain, Boolean eligible, BigDecimal minimum,
                           BigDecimal maximum, BigDecimal multiple, BigDecimal cost, BigDecimal fixedCost,
                           BigDecimal contribution, BigDecimal coverage, Map<String,BigDecimal> use, String exclusiveGroup) {}
    public record CapacityPlan(List<Resource> resources, List<Activity> activities, Objective objective,
                               BigDecimal budget, BigDecimal minimumCoverage, Map<String,BigDecimal> baseline) {}
    public record LoadItem(String name, String unit, Boolean indivisible, Boolean eligible, BigDecimal quantity,
                           BigDecimal weight, BigDecimal volume, BigDecimal benefit) {}
    public record MeasuredItem(UUID productId, String name, Boolean indivisible, Boolean eligible, BigDecimal quantity, BigDecimal benefit) {}
    public record VehicleLoad(UUID vehicleId, List<LoadItem> assumptions, List<MeasuredItem> measuredItems) {}
    public record LoadPlan(BigDecimal weightCapacity, BigDecimal volumeCapacity, List<LoadItem> items) {}
    public record Task(String name, BigDecimal workload, Boolean mandatory, BigDecimal priority) {}
    public record Team(String name, BigDecimal capacity, Integer maximumTasks) {}
    public record Match(String team, String task, Boolean eligible, BigDecimal cost) {}
    public record AssignmentPlan(List<Team> teams, List<Task> tasks, List<Match> matches, Boolean balanceWorkload) {}
    public record Product(String name, String unit, Boolean integer, BigDecimal weight, BigDecimal volume) {}
    public record Stock(String origin, String product, BigDecimal available) {}
    public record Requirement(String destination, String product, BigDecimal quantity) {}
    public record Route(String name, String origin, String destination, BigDecimal weightCapacity, BigDecimal volumeCapacity, BigDecimal fixedCost) {}
    public record ShippingOffer(String route, String product, BigDecimal costPerUnit, Boolean eligible) {}
    public record TransportPlan(List<Product> products, List<Stock> stocks, List<Requirement> demands,
                                List<Route> routes, List<ShippingOffer> offers, Map<String,BigDecimal> baseline) {}
    public record ScenarioComparison(List<CapacityPlan> capacityPlans,List<TransportPlan> transportPlans) {}
    public record Strategies(CapacityPlan plan, List<BigDecimal> coverageThresholds) {}
    public record Decision(String name, String unit, BigDecimal quantity, BigDecimal cost, BigDecimal contribution, BigDecimal coverage) {}
    public record PlanResult(Result solver, List<Decision> decisions, BigDecimal totalCost, BigDecimal totalContribution, BigDecimal totalCoverage) {}
    public record ErpStock(UUID productId, UUID warehouseId, String origin, String product) {}
    public record ErpTransport(TransportPlan plan, List<ErpStock> bindings) {}
    public record ForecastCapacity(com.distribumind.modules.planning.presentation.dto.ForecastDtos.Request forecast, CapacityPlan plan, String activity) {}
    public record ForecastPlanResult(com.distribumind.modules.planning.presentation.dto.ForecastDtos.Response forecast, PlanResult optimization) {}
    public record ErpCapacity(UUID productId, UUID warehouseId, CapacityPlan plan, String activity) {}
}
