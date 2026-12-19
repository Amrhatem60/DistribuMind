package com.distribumind.modules.optimization;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.distribumind.modules.optimization.OptimizationModel.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class OptimizationServiceTest {
    private final OptimizationService service = new OptimizationService();

    @Test
    void transportationMatchesOwnerExampleAndIsRepeatable() {
        Scenario scenario = allocation(Type.TRANSPORTATION, 500, Map.of("Cairo", n(0), "Giza", n(0), "Alexandria", n(500)));
        Result result = service.solve(scenario);
        assertThat(result.status()).isEqualTo(Status.OPTIMAL);
        assertThat(result.objective()).isEqualByComparingTo("3100");
        assertThat(result.assignments()).extracting(Assignment::quantity).containsExactly(n(200), n(300), n(0));
        assertThat(result.comparison().baselineObjective()).isEqualByComparingTo("6000");
        assertThat(result.comparison().improvement()).isEqualByComparingTo("2900");
        assertThat(result.comparison().improvementPercent().doubleValue()).isBetween(48.3333, 48.3334);
        assertThat(result.constraints()).extracting(Utilization::slack).containsExactly(n(0), n(100), n(1000), n(0));
        assertThat(service.solve(scenario)).isEqualTo(result);
    }

    @Test
    void rejectsInsufficientStockAndDisconnectedDemand() {
        assertThat(service.solve(allocation(Type.WAREHOUSE, 1601, null)).status()).isEqualTo(Status.INFEASIBLE);
        Allocation input = new Allocation(List.of(new Supply("A", n(20))), List.of(new Demand("One", n(2)),
                new Demand("Two", n(2))), List.of(new Route("Eligible", "A", "One", n(1))), true);
        Result result = service.solve(new Scenario(Type.WAREHOUSE, "units", "EGP", null, input, null, null));
        assertThat(result.status()).isEqualTo(Status.INFEASIBLE);
    }

    @Test
    void capacityAndEligibilityApplyToResourceAllocation() {
        var input = new Allocation(List.of(new Supply("Internal", n(24)), new Supply("Contract", n(48))),
                List.of(new Demand("Packing", n(40)), new Demand("Checks", n(10))),
                List.of(new Route("Internal packing", "Internal", "Packing", n(60)),
                        new Route("Contract packing", "Contract", "Packing", n(95)),
                        new Route("Internal checks", "Internal", "Checks", n(60))), true);
        Result result = service.solve(new Scenario(Type.RESOURCE, "hours", "EGP", null, input, null, null));
        assertThat(result.status()).isEqualTo(Status.OPTIMAL);
        assertThat(result.assignments()).extracting(Assignment::quantity).containsExactly(n(14), n(26), n(10));
        assertThat(result.objective()).isEqualByComparingTo("3910");
    }

    @Test
    void eoqMatchesOwnerExampleAndHandlesIndivisibility() {
        Result continuous = eoq(n(10000), n(100), n(2), false);
        assertThat(continuous.status()).isEqualTo(Status.OPTIMAL);
        assertThat(continuous.assignments().get(0).quantity()).isEqualByComparingTo("1000");
        assertThat(continuous.objective()).isEqualByComparingTo("2000");
        assertThat(eoq(n(2), n(1), n(1), true).assignments().get(0).quantity()).isEqualByComparingTo("2");
        assertThat(eoq(n(10), n(1), n(3), true).assignments().get(0).quantity()).isEqualByComparingTo("3");
        assertThat(eoq(n(1), n(1), n(10), true).assignments().get(0).quantity()).isEqualByComparingTo("1");
        assertThat(eoq(n(0), n(100), n(2), false).status()).isEqualTo(Status.INVALID_INPUT);
    }

    @Test
    void lpSupportsNegativeValuesMinimizationAndMixedIntegerMaximization() {
        var minimum = new LinearProblem(Goal.MINIMIZE, List.of(new Variable("x", n(2), n(-4), null, false)), List.of());
        assertThat(service.solve(linear(minimum)).objective()).isEqualByComparingTo("-8");
        var maximum = new LinearProblem(Goal.MAXIMIZE, List.of(new Variable("x", n(3), n(0), null, true),
                new Variable("y", n(2), n(0), n(1), false)),
                List.of(new Constraint("Capacity", List.of(n(2), n(1)), null, new BigDecimal("4.5"))));
        Result result = service.solve(linear(maximum));
        assertThat(result.status()).isEqualTo(Status.OPTIMAL);
        assertThat(result.assignments().get(0).quantity()).isEqualByComparingTo("2");
        var tolerance = within(new BigDecimal("0.0000001"));
        assertThat(result.assignments().get(1).quantity()).isCloseTo(new BigDecimal("0.5"), tolerance);
        assertThat(result.objective()).isCloseTo(n(7), tolerance);
        assertThat(result.constraints().get(0).activity()).isCloseTo(new BigDecimal("4.5"), tolerance);
    }

    @Test
    void recognizesUnboundedLpAndInvalidInputs() {
        var variable = new Variable("x", n(1), n(0), null, false);
        assertThat(service.solve(linear(new LinearProblem(Goal.MAXIMIZE, List.of(variable), List.of()))).status())
                .isEqualTo(Status.UNBOUNDED);
        var dimension = new Constraint("Capacity", List.of(), null, n(1));
        assertThat(service.solve(linear(new LinearProblem(Goal.MINIMIZE, List.of(variable), List.of(dimension)))).status())
                .isEqualTo(Status.INVALID_INPUT);
        var badBounds = new Variable("x", n(1), n(3), n(2), false);
        assertThat(service.solve(linear(new LinearProblem(Goal.MINIMIZE, List.of(badBounds), List.of()))).status())
                .isEqualTo(Status.INVALID_INPUT);
        var missingCost = new Allocation(List.of(new Supply("A", n(20))), List.of(new Demand("B", n(10))),
                List.of(new Route("Lane", "A", "B", null)), true);
        assertThat(service.solve(new Scenario(Type.WAREHOUSE, "units", "EGP", null, missingCost, null, null)).status())
                .isEqualTo(Status.INVALID_INPUT);
        assertThat(service.solve(new Scenario(Type.EOQ, "units", "apples", null, null,
                new Eoq(n(100), n(2), n(1), true, null), null)).status()).isEqualTo(Status.INVALID_INPUT);
    }

    @Test
    void ignoresAnInfeasibleBaselineWithAWarning() {
        Result result = service.solve(allocation(Type.TRANSPORTATION, 500, Map.of("Cairo", n(500), "Giza", n(0), "Alexandria", n(0))));
        assertThat(result.status()).isEqualTo(Status.OPTIMAL);
        assertThat(result.comparison()).isNull();
        assertThat(result.warnings()).anyMatch(message -> message.startsWith("Baseline skipped"));
    }

    @Test
    void independentlyVerifiesFeasibleIncumbentsAndRejectsBadSolverOutput() {
        var problem = linear(new LinearProblem(Goal.MAXIMIZE, List.of(new Variable("x", n(3), n(0), n(4), true)),
                List.of(new Constraint("Cap", List.of(n(1)), null, n(2)))));
        assertThat(withOutcome(Status.FEASIBLE, 3, n(1)).solve(problem).status()).isEqualTo(Status.FEASIBLE);
        assertThat(withOutcome(Status.OPTIMAL, 4, n(1)).solve(problem).status()).isEqualTo(Status.NO_SOLUTION);
        assertThat(withOutcome(Status.OPTIMAL, 9, n(3)).solve(problem).status()).isEqualTo(Status.NO_SOLUTION);
        assertThat(withOutcome(Status.OPTIMAL, 4.5, new BigDecimal("1.5")).solve(problem).status())
                .isEqualTo(Status.NO_SOLUTION);
    }

    private OptimizationService withOutcome(Status status, double objective, BigDecimal value) {
        return new OptimizationService(input -> new LinearSolver.Outcome(status, objective, List.of(value)));
    }

    private static Scenario linear(LinearProblem problem) {
        return new Scenario(Type.LINEAR, "units", "EGP", problem, null, null, null);
    }

    private Result eoq(BigDecimal demand, BigDecimal order, BigDecimal holding, boolean whole) {
        return service.solve(new Scenario(Type.EOQ, "units", "EGP", null, null, new Eoq(demand, order, holding, whole, null), null));
    }

    private static Scenario allocation(Type type, long demand, Map<String, BigDecimal> baseline) {
        var input = new Allocation(List.of(new Supply("Cairo", n(200)), new Supply("Giza", n(400)),
                new Supply("Alexandria", n(1000))), List.of(new Demand("Hub", n(demand))),
                List.of(new Route("Cairo", "Cairo", "Hub", n(5)), new Route("Giza", "Giza", "Hub", n(7)),
                        new Route("Alexandria", "Alexandria", "Hub", n(12))), true);
        return new Scenario(type, "units", "EGP", null, input, null, baseline);
    }

    private static BigDecimal n(long value) {
        return BigDecimal.valueOf(value);
    }
}
