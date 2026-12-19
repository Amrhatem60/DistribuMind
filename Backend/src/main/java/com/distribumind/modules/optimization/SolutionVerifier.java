package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import static com.distribumind.modules.optimization.OptimizationModel.*;

final class SolutionVerifier {
    static final MathContext CALCULATION = MathContext.DECIMAL128;
    private static final BigDecimal ABSOLUTE = new BigDecimal("0.0000001");
    private static final BigDecimal RELATIVE = new BigDecimal("0.0000000001");
    private static final BigDecimal MAX_BOUND_TOLERANCE = new BigDecimal("0.0001");

    private SolutionVerifier() {}

    record Verified(BigDecimal objective, List<Assignment> assignments, List<Utilization> constraints) {}

    static Verified verify(LinearProblem problem, List<BigDecimal> values, boolean exact) {
        if (values.size() != problem.variables().size()) return null;
        List<BigDecimal> normalized = new ArrayList<>();
        List<Assignment> assignments = new ArrayList<>();
        BigDecimal objective = BigDecimal.ZERO;
        for (int i = 0; i < values.size(); i++) {
            Variable variable = problem.variables().get(i);
            BigDecimal value = values.get(i);
            if (variable.integer()) {
                BigDecimal whole = value.setScale(0, RoundingMode.HALF_EVEN);
                if (difference(value, whole).compareTo(exact ? BigDecimal.ZERO : ABSOLUTE) > 0) return null;
                value = whole;
            }
            if (!within(value, variable.lower(), variable.upper(), exact || variable.integer())) return null;
            normalized.add(value);
            BigDecimal contribution = value.multiply(variable.objective());
            assignments.add(new Assignment(variable.name(), value, variable.objective(), contribution));
            objective = objective.add(contribution);
        }
        boolean exactConstraints = exact || problem.variables().stream().allMatch(Variable::integer);
        List<Utilization> constraints = new ArrayList<>();
        for (Constraint constraint : problem.constraints()) {
            BigDecimal activity = BigDecimal.ZERO;
            for (int i = 0; i < values.size(); i++) {
                activity = activity.add(normalized.get(i).multiply(constraint.coefficients().get(i)));
            }
            if (!within(activity, constraint.lower(), constraint.upper(), exactConstraints)) return null;
            BigDecimal slack = null;
            if (constraint.lower() != null) slack = activity.subtract(constraint.lower());
            if (constraint.upper() != null) {
                BigDecimal upperSlack = constraint.upper().subtract(activity);
                slack = slack == null ? upperSlack : slack.min(upperSlack);
            }
            constraints.add(new Utilization(constraint.name(), activity, constraint.lower(), constraint.upper(),
                    slack == null ? null : slack.max(BigDecimal.ZERO)));
        }
        return new Verified(objective, assignments, constraints);
    }

    static boolean agrees(BigDecimal computed, double reported) {
        if (!Double.isFinite(reported)) return false;
        return agrees(computed, BigDecimal.valueOf(reported));
    }

    static boolean agrees(BigDecimal computed, BigDecimal reported) {
        return difference(computed, reported).compareTo(tolerance(computed)) <= 0;
    }

    private static boolean within(BigDecimal value, BigDecimal lower, BigDecimal upper, boolean exact) {
        return (lower == null || lower.subtract(value).compareTo(boundTolerance(lower, exact)) <= 0)
                && (upper == null || value.subtract(upper).compareTo(boundTolerance(upper, exact)) <= 0);
    }

    private static BigDecimal boundTolerance(BigDecimal bound, boolean exact) {
        return exact ? BigDecimal.ZERO : tolerance(bound).min(MAX_BOUND_TOLERANCE);
    }

    private static BigDecimal tolerance(BigDecimal reference) {
        return ABSOLUTE.max(reference.abs().multiply(RELATIVE));
    }

    private static BigDecimal difference(BigDecimal value, BigDecimal reference) {
        return value.subtract(reference).abs();
    }
}
