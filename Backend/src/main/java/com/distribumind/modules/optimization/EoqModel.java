package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import static com.distribumind.modules.optimization.OptimizationModel.*;
import static com.distribumind.modules.optimization.ProblemValidation.*;
import static com.distribumind.modules.optimization.SolutionVerifier.CALCULATION;

final class EoqModel {
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private EoqModel() {}

    static Result solve(Eoq input) {
        require(input != null && input.wholeUnits() != null, "Choose a continuous or whole-unit order size.");
        positive(input.annualDemand(), "Annual demand", false);
        positive(input.orderingCost(), "Ordering cost", false);
        positive(input.annualHoldingCost(), "Annual holding cost", false);

        BigDecimal orderFactor = input.annualDemand().multiply(input.orderingCost());
        BigDecimal holdingFactor = input.annualHoldingCost().divide(TWO);
        BigDecimal quantity = orderFactor.divide(holdingFactor, CALCULATION).sqrt(CALCULATION);
        if (input.wholeUnits()) {
            quantity = quantity.setScale(0, RoundingMode.FLOOR).max(BigDecimal.ONE);
            if (adjacentCostSign(orderFactor, holdingFactor, quantity) < 0) quantity = quantity.add(BigDecimal.ONE);
        }

        BigDecimal orderCost = orderFactor.divide(quantity, CALCULATION);
        BigDecimal holdingCost = holdingFactor.multiply(quantity);
        boolean verified = input.wholeUnits()
                ? adjacentCostSign(orderFactor, holdingFactor, quantity) >= 0
                    && (quantity.equals(BigDecimal.ONE)
                        || adjacentCostSign(orderFactor, holdingFactor, quantity.subtract(BigDecimal.ONE)) <= 0)
                : SolutionVerifier.agrees(orderCost, holdingCost);
        if (!verified) return Result.status(Status.NO_SOLUTION, "The order size failed independent verification.");

        BigDecimal total = orderCost.add(holdingCost);
        Comparison comparison = null;
        List<String> warnings = new ArrayList<>();
        if (input.baselineQuantity() != null) {
            try {
                positive(input.baselineQuantity(), "Baseline order size", input.wholeUnits());
                BigDecimal baseline = orderFactor.divide(input.baselineQuantity(), CALCULATION)
                        .add(holdingFactor.multiply(input.baselineQuantity()));
                comparison = OptimizationService.compare(Goal.MINIMIZE, baseline, total);
            } catch (IllegalArgumentException exception) {
                warnings.add("Baseline skipped. " + exception.getMessage());
            }
        }
        return new Result(Status.OPTIMAL, "The order size minimizes annual ordering and holding cost.", total,
                List.of(new Assignment("Order quantity", quantity, null, null)), List.of(), comparison,
                List.of("Constant known annual demand and constant ordering and holding costs.",
                        "Replenishment arrives in one batch with known lead time. No shortages, safety stock or quantity discounts.",
                        "Annual objective includes ordering and holding costs. Purchase cost is excluded.",
                        input.wholeUnits() ? "Order sizes are positive whole units." : "Order sizes are continuous."),
                warnings);
    }

    // The sign of C(q + 1) − C(q) follows from multiplying by the positive denominator q(q + 1).
    private static int adjacentCostSign(BigDecimal orderFactor, BigDecimal holdingFactor, BigDecimal quantity) {
        return holdingFactor.multiply(quantity).multiply(quantity.add(BigDecimal.ONE)).compareTo(orderFactor);
    }
}
