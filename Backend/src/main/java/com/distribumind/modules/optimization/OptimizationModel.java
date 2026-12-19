package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public final class OptimizationModel {
    private OptimizationModel() {}

    public enum Type { LINEAR, TRANSPORTATION, WAREHOUSE, RESOURCE, EOQ }
    public enum Goal { MINIMIZE, MAXIMIZE }
    public enum Status { OPTIMAL, FEASIBLE, INFEASIBLE, UNBOUNDED, INVALID_INPUT, NO_SOLUTION, BUSY }

    public record Scenario(Type type, String quantityUnit, String objectiveUnit, LinearProblem linear,
                           Allocation allocation, Eoq eoq, Map<String, BigDecimal> baseline) {}

    public record LinearProblem(Goal goal, List<Variable> variables, List<Constraint> constraints) {}
    public record Variable(String name, BigDecimal objective, BigDecimal lower, BigDecimal upper, Boolean integer) {}
    public record Constraint(String name, List<BigDecimal> coefficients, BigDecimal lower, BigDecimal upper) {}

    public record Allocation(List<Supply> sources, List<Demand> demands, List<Route> routes, Boolean integer) {}
    public record Supply(String name, BigDecimal capacity) {}
    public record Demand(String name, BigDecimal quantity) {}
    public record Route(String name, String source, String demand, BigDecimal unitCost) {}

    public record Eoq(BigDecimal annualDemand, BigDecimal orderingCost, BigDecimal annualHoldingCost,
                      Boolean wholeUnits, BigDecimal baselineQuantity) {}

    public record Assignment(String name, BigDecimal quantity, BigDecimal unitValue, BigDecimal contribution) {}
    public record Utilization(String name, BigDecimal activity, BigDecimal lower, BigDecimal upper, BigDecimal slack) {}
    public record Comparison(BigDecimal baselineObjective, BigDecimal improvement, BigDecimal improvementPercent) {}

    public record Result(Status status, String message, BigDecimal objective, List<Assignment> assignments,
                         List<Utilization> constraints, Comparison comparison, List<String> assumptions,
                         List<String> warnings) {
        public static Result status(Status status, String message) {
            return new Result(status, message, null, List.of(), List.of(), null, List.of(), List.of());
        }
    }
}
