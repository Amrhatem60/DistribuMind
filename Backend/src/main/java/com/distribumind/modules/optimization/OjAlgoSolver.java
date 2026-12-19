package com.distribumind.modules.optimization;

import org.ojalgo.optimisation.ExpressionsBasedModel;
import org.ojalgo.optimisation.Optimisation;
import org.ojalgo.optimisation.integer.IntegerStrategy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static com.distribumind.modules.optimization.OptimizationModel.*;

final class OjAlgoSolver implements LinearSolver {
    @Override
    public Outcome solve(LinearProblem problem) {
        var model = new ExpressionsBasedModel();
        model.options.time_abort = 2000;
        model.options.time_suffice = 2000;
        model.options.iterations_abort = 20_000;
        model.options.iterations_suffice = 20_000;
        model.options.integer(IntegerStrategy.newConfigurable()
                .withParallelism(() -> 1));
        try {
            for (Variable variable : problem.variables()) {
                var term = model.newVariable(variable.name()).weight(variable.objective()).integer(variable.integer());
                if (variable.lower() != null) term.lower(variable.lower());
                if (variable.upper() != null) term.upper(variable.upper());
            }
            for (Constraint constraint : problem.constraints()) {
                var expression = model.newExpression(constraint.name());
                if (constraint.lower() != null) expression.lower(constraint.lower());
                if (constraint.upper() != null) expression.upper(constraint.upper());
                for (int i = 0; i < constraint.coefficients().size(); i++) {
                    if (constraint.coefficients().get(i).signum() != 0) {
                        expression.set(i, constraint.coefficients().get(i));
                    }
                }
            }
            Optimisation.Result solution = problem.goal() == Goal.MINIMIZE ? model.minimise() : model.maximise();
            Status status = switch (solution.getState()) {
                case OPTIMAL, DISTINCT -> Status.OPTIMAL;
                case FEASIBLE -> Status.FEASIBLE;
                case INFEASIBLE -> Status.INFEASIBLE;
                case UNBOUNDED -> Status.UNBOUNDED;
                default -> Status.NO_SOLUTION;
            };
            if (status != Status.OPTIMAL && status != Status.FEASIBLE) {
                return new Outcome(status, Double.NaN, List.of());
            }
            List<BigDecimal> values = new ArrayList<>(problem.variables().size());
            for (int i = 0; i < problem.variables().size(); i++) values.add(solution.get(i));
            return new Outcome(status, solution.getValue(), values);
        } finally {
            model.dispose();
        }
    }
}
