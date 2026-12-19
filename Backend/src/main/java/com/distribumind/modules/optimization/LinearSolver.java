package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.util.List;

import static com.distribumind.modules.optimization.OptimizationModel.*;

interface LinearSolver {
    Outcome solve(LinearProblem problem);

    record Outcome(Status status, double objective, List<BigDecimal> values) {}
}
