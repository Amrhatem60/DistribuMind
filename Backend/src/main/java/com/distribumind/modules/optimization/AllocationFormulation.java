package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static com.distribumind.modules.optimization.OptimizationModel.*;
import static com.distribumind.modules.optimization.ProblemValidation.*;

final class AllocationFormulation {
    private AllocationFormulation() {}

    static LinearProblem build(Allocation input) {
        require(input != null && input.integer() != null, "Choose whether quantities must be whole.");
        rows(input.sources(), 1, 30, "sources");
        rows(input.demands(), 1, 30, "demands");
        rows(input.routes(), 1, 120, "eligible routes");
        Set<String> sources = new HashSet<>();
        Set<String> demands = new HashSet<>();
        Set<String> names = new HashSet<>();
        Set<List<String>> pairs = new HashSet<>();
        List<Variable> variables = new ArrayList<>();
        List<Constraint> constraints = new ArrayList<>();
        for (Supply source : input.sources()) {
            unique(sources, source.name(), "source");
            nonnegative(source.capacity(), "Capacity for " + source.name(), input.integer());
            constraints.add(new Constraint("Supply · " + source.name(), coefficients(input.routes(), source.name(), true),
                    null, source.capacity()));
        }
        for (Demand demand : input.demands()) {
            unique(demands, demand.name(), "demand");
            nonnegative(demand.quantity(), "Demand for " + demand.name(), input.integer());
            constraints.add(new Constraint("Demand · " + demand.name(), coefficients(input.routes(), demand.name(), false),
                    demand.quantity(), demand.quantity()));
        }
        for (Route route : input.routes()) {
            unique(names, route.name(), "route");
            require(sources.contains(route.source()) && demands.contains(route.demand()),
                    "Choose a source and demand for " + route.name() + ".");
            require(pairs.add(List.of(route.source(), route.demand())), "Enter each eligible source–demand pair once.");
            nonnegative(route.unitCost(), "Unit cost for " + route.name(), false);
            variables.add(new Variable(route.name(), route.unitCost(), BigDecimal.ZERO, null, input.integer()));
        }
        return new LinearProblem(Goal.MINIMIZE, variables, constraints);
    }

    private static List<BigDecimal> coefficients(List<Route> routes, String name, boolean source) {
        return routes.stream().map(route -> Objects.equals(name, source ? route.source() : route.demand())
                ? BigDecimal.ONE : BigDecimal.ZERO).toList();
    }
}
