package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.distribumind.modules.planning.presentation.dto.ForecastDtos;
import static com.distribumind.modules.optimization.OptimizationModel.*;

public final class RiskPlanningModels {
    private RiskPlanningModels() {}
    public record Supplier(String name, Boolean eligible, BigDecimal minimum, BigDecimal multiple, BigDecimal fixedCost) {}
    public record Terms(BigDecimal price, BigDecimal transportPerUnit, BigDecimal capacity, Integer leadDays) {}
    public record ScenarioInput(String name, BigDecimal probability, BigDecimal demand, BigDecimal budget,
                                BigDecimal storage, Integer horizonDays, Map<String,Terms> terms,
                                BigDecimal recourseCapacity, BigDecimal recoursePrice, BigDecimal shortagePenalty,
                                BigDecimal maximumUnmet, BigDecimal contributionPerServedUnit) {}
    public record Plan(String unit, Boolean integer, BigDecimal openingAvailable, List<Supplier> suppliers,
                       List<ScenarioInput> scenarios, Map<String,BigDecimal> fixedOrders) {}
    public record SimulationRequest(Plan plan, Integer count, Long seed) {}
    public record ErpPlan(UUID productId, UUID warehouseId, Plan plan) {}
    public record RedistributionScenario(String name, Map<String,BigDecimal> demand, BigDecimal laneCapacityFactor, BigDecimal transportCostFactor) {}
    public record RedistributionRequest(AdvancedProcurementModels.RebalanceRequest base, List<AdvancedProcurementModels.Transfer> fixedTransfers, List<RedistributionScenario> scenarios) {}
    public record RedistributionOutcome(String scenario, BigDecimal projectedShortage, BigDecimal transferCost, boolean sourceBufferViolated, boolean routeCapacityViolated, List<AdvancedProcurementModels.SiteBalance> balances) {}
    public record RedistributionRisk(List<AdvancedProcurementModels.Transfer> transfers, List<RedistributionOutcome> outcomes, List<String> assumptions) {}
    public record ErpSimulation(UUID productId, UUID warehouseId, SimulationRequest simulation) {}
    public record ErpSimulationResult(Plan plan, SimulationResult simulation) {}
    public record ForecastSimulation(ForecastPlan input, Integer count, Long seed) {}
    public record ForecastSimulationResult(ForecastDtos.Response forecast, boolean eligible, Plan plan, SimulationResult simulation) {}
    public record ErpRisk(Plan plan, StressResult stress) {}
    public record ErpOptimization(Plan plan, OptimizationResult optimization) {}
    public record ForecastPlan(ForecastDtos.Request forecast, Plan plan, List<BigDecimal> demandFactors) {}
    public record ForecastRisk(ForecastDtos.Response forecast, boolean eligible, Plan plan, StressResult stress) {}
    public record Outcome(String scenario, BigDecimal probability, BigDecimal demand, BigDecimal arrived,
                          BigDecimal recourse, BigDecimal unmet, BigDecimal cost, BigDecimal economicCost,
                          BigDecimal contribution, BigDecimal budget, BigDecimal storageUsed,
                          boolean exceedsBudget, boolean exceedsStorage, boolean exceedsSupply, boolean lateOrder,
                          boolean demandCovered, boolean feasible) {}
    public record Exact(BigDecimal expectedDemand, BigDecimal expectedUnmet, BigDecimal shortageProbability,
                        BigDecimal budgetProbability, BigDecimal capacityProbability, BigDecimal expectedCost,
                        BigDecimal expectedContribution) {}
    public record StressResult(List<Outcome> outcomes, Exact exact, BigDecimal worstUnmet, BigDecimal worstCost,
                               List<String> assumptions) {}
    public record Histogram(BigDecimal lower, BigDecimal upper, int count) {}
    public record Summary(BigDecimal mean, BigDecimal median, BigDecimal standardDeviation, BigDecimal p05,
                          BigDecimal p95, BigDecimal minimum, BigDecimal maximum, List<Histogram> histogram) {}
    public record SimulationResult(int count, long seed, Summary demand, Summary cost, Summary unmet, Summary contribution,
                                   BigDecimal shortageProbability, BigDecimal budgetProbability, BigDecimal capacityProbability,
                                   Exact exact, List<String> assumptions) {}
    public record OptimizationResult(Result solver, Map<String,BigDecimal> orders, StressResult assessment,
                                     Map<String,BigDecimal> baselineOrders, StressResult baseline,
                                     BigDecimal baseProtectionCost, List<String> assumptions) {}
}
