package com.distribumind.modules.optimization;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;

import static com.distribumind.modules.optimization.OptimizationModel.*;
import static com.distribumind.modules.optimization.ProblemValidation.*;

@Service
public class OptimizationService {
    private static final Logger LOG = LoggerFactory.getLogger(OptimizationService.class);
    private final Semaphore slots = new Semaphore(2);
    private final LinearSolver solver;

    public OptimizationService() {
        this(new OjAlgoSolver());
    }

    OptimizationService(LinearSolver solver) {
        this.solver = solver;
    }

    @PreAuthorize("hasAnyRole('MANAGER','ADMIN','SUPER_ADMIN')")
    public Result solve(Scenario scenario) {
        return solveScenario(scenario);
    }

    @PreAuthorize("hasAnyRole('MANAGER','PURCHASING','SUPER_ADMIN','WAREHOUSE')")
    public Result solveEoq(Eoq input, String quantityUnit, String currency) {
        return solveScenario(new Scenario(Type.EOQ, quantityUnit, currency, null, null, input, null));
    }

    private Result solveScenario(Scenario scenario) {
        if (!slots.tryAcquire()) return Result.status(Status.BUSY, "The solver is busy. Try again in a moment.");
        try {
            require(scenario != null && scenario.type() != null, "Choose a model.");
            label(scenario.quantityUnit(), "quantity unit");
            label(scenario.objectiveUnit(), "objective unit");
            if (scenario.type() != Type.LINEAR) currency(scenario.objectiveUnit());
            require((scenario.linear() != null) == (scenario.type() == Type.LINEAR)
                            && (scenario.eoq() != null) == (scenario.type() == Type.EOQ)
                            && (scenario.allocation() != null) == isAllocation(scenario.type()),
                    "Send exactly the inputs for the selected model.");
            if (scenario.type() == Type.EOQ) {
                require(scenario.baseline() == null, "Enter an EOQ baseline as an order quantity.");
                return EoqModel.solve(scenario.eoq());
            }

            LinearProblem problem;
            if (scenario.type() == Type.LINEAR) {
                problem = scenario.linear();
                linear(problem);
            } else {
                problem = AllocationFormulation.build(scenario.allocation());
            }
            return solveLinear(problem, scenario);
        } catch (IllegalArgumentException exception) {
            return Result.status(Status.INVALID_INPUT, exception.getMessage());
        } finally {
            slots.release();
        }
    }

    private Result solveLinear(LinearProblem problem, Scenario scenario) {
        List<String> assumptions = assumptions(scenario);
        List<String> warnings = new ArrayList<>();
        LinearSolver.Outcome raw;
        try {
            raw = solver.solve(problem);
        } catch (RuntimeException exception) {
            LOG.warn("Optimization solver failed ({})", exception.getClass().getSimpleName());
            raw = new LinearSolver.Outcome(Status.NO_SOLUTION, Double.NaN, List.of());
        }
        if (raw.status() != Status.OPTIMAL && raw.status() != Status.FEASIBLE) {
            String message = switch (raw.status()) {
                case INFEASIBLE -> isAllocation(scenario.type())
                        ? "Available capacity or eligible routes cannot satisfy all demand."
                        : "No values satisfy all constraints and bounds.";
                case UNBOUNDED -> "The objective can improve without limit. Review variable bounds and constraints.";
                default -> "The solver did not return a verifiable solution. Review the model or try a smaller scenario.";
            };
            return new Result(raw.status(), message, null, List.of(), List.of(), null, assumptions, warnings);
        }
        var verified = SolutionVerifier.verify(problem, raw.values(), false);
        if (verified == null || !SolutionVerifier.agrees(verified.objective(), raw.objective())) {
            return new Result(Status.NO_SOLUTION, "The result failed independent numerical verification.", null,
                    List.of(), List.of(), null, assumptions, warnings);
        }
        Comparison comparison = baseline(scenario.baseline(), problem, verified.objective(), warnings);
        if (raw.status() == Status.FEASIBLE) warnings.add("The solver found a feasible solution before proving optimality.");
        String message = raw.status() == Status.OPTIMAL
                ? "Optimal solution verified within numerical tolerances." : "Feasible solution verified.";
        return new Result(raw.status(), message, verified.objective(), verified.assignments(), verified.constraints(),
                comparison, assumptions, warnings);
    }

    private static Comparison baseline(Map<String, BigDecimal> baseline, LinearProblem problem, BigDecimal objective,
                                       List<String> warnings) {
        if (baseline == null) return null;
        var expected = problem.variables().stream().map(Variable::name).collect(Collectors.toCollection(HashSet::new));
        try {
            require(expected.equals(baseline.keySet()), "Enter a baseline value for each decision variable.");
            List<BigDecimal> values = problem.variables().stream().map(variable -> baseline.get(variable.name())).toList();
            for (BigDecimal value : values) number(value, "Baseline quantity");
            var verified = SolutionVerifier.verify(problem, values, true);
            require(verified != null, "Baseline quantities must satisfy the same bounds, domains and constraints.");
            return compare(problem.goal(), verified.objective(), objective);
        } catch (IllegalArgumentException exception) {
            warnings.add("Baseline skipped. " + exception.getMessage());
            return null;
        }
    }

    static Comparison compare(Goal goal, BigDecimal baseline, BigDecimal proposed) {
        BigDecimal difference = goal == Goal.MINIMIZE ? baseline.subtract(proposed) : proposed.subtract(baseline);
        BigDecimal percent = baseline.signum() > 0
                ? difference.multiply(BigDecimal.valueOf(100)).divide(baseline, SolutionVerifier.CALCULATION)
                : null;
        return new Comparison(baseline, difference, percent);
    }

    private static boolean isAllocation(Type type) {
        return type == Type.TRANSPORTATION || type == Type.WAREHOUSE || type == Type.RESOURCE;
    }

    private static List<String> assumptions(Scenario scenario) {
        return switch (scenario.type()) {
            case LINEAR -> List.of("The objective and every constraint are additive and linear.",
                    "Use a common objective unit. Choose coefficients that put every term in the same unit within each constraint.");
            case TRANSPORTATION -> List.of("Each destination receives its exact demand and each origin can leave supply unused.",
                    "Only listed lanes are eligible. Unit transport costs are constant, with one shared quantity unit.");
            case WAREHOUSE -> List.of("Plan one item at a time using available stock and fulfillment costs supplied for the scenario.",
                    "Each demand is fulfilled exactly through listed eligible warehouses. Stock inputs represent a point in time.");
            case RESOURCE -> List.of("One interchangeable resource is measured in a shared unit. Each requirement is met exactly.",
                    "Capacities and unit costs are fixed. Only listed assignments are eligible.");
            default -> List.of();
        };
    }
}
