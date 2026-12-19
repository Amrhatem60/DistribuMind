package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.distribumind.modules.optimization.OptimizationModel.*;

final class ProblemValidation {
    private static final BigDecimal MAX = new BigDecimal("1000000000");
    private static final BigDecimal MIN = new BigDecimal("0.000001");

    private ProblemValidation() {}

    static void linear(LinearProblem problem) {
        require(problem != null && problem.goal() != null, "Choose an objective direction.");
        rows(problem.variables(), 1, 120, "variables");
        rows(problem.constraints(), 0, 80, "constraints");
        Set<String> names = new HashSet<>();
        for (Variable variable : problem.variables()) {
            unique(names, variable.name(), "variable");
            number(variable.objective(), "Objective coefficient for " + variable.name());
            require(variable.integer() != null, "Choose the domain for " + variable.name() + ".");
            bounds(variable.lower(), variable.upper(), variable.name());
        }
        names.clear();
        for (Constraint constraint : problem.constraints()) {
            unique(names, constraint.name(), "constraint");
            require(constraint.lower() != null || constraint.upper() != null,
                    "Enter a lower or upper bound for " + constraint.name() + ".");
            bounds(constraint.lower(), constraint.upper(), constraint.name());
            require(constraint.coefficients() != null && constraint.coefficients().size() == problem.variables().size(),
                    "Enter one coefficient per variable for " + constraint.name() + ".");
            for (BigDecimal coefficient : constraint.coefficients()) number(coefficient, "Constraint coefficient");
        }
    }

    static void rows(List<?> list, int min, int max, String label) {
        require(list != null && list.size() >= min && list.size() <= max
                && list.stream().noneMatch(java.util.Objects::isNull),
                "Enter " + min + " to " + max + " valid " + label + ".");
    }

    static void unique(Set<String> names, String name, String label) {
        label(name, label);
        require(names.add(name), "Duplicate " + label + " name: " + name + ".");
    }

    static void label(String value, String label) {
        require(value != null && !value.isBlank() && value.length() <= 80 && value.equals(value.strip())
                        && value.codePoints().noneMatch(Character::isISOControl),
                "Enter a valid " + label + " (1 to 80 characters).");
    }

    static void currency(String value) {
        Currency currency;
        try {
            currency = Currency.getInstance(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Enter a three-letter currency code, such as EGP.");
        }
        require(currency.getDefaultFractionDigits() >= 0, "Enter a currency used for monetary costs, such as EGP.");
    }

    static void number(BigDecimal value, String label) {
        require(value != null && value.scale() >= -9 && value.scale() <= 6 && value.abs().compareTo(MAX) <= 0
                        && (value.signum() == 0 || value.abs().compareTo(MIN) >= 0),
                label + " must be a number within ±1 billion with up to six decimal places.");
    }

    static void nonnegative(BigDecimal value, String label, boolean whole) {
        number(value, label);
        require(value.signum() >= 0, label + " must be nonnegative.");
        require(!whole || value.stripTrailingZeros().scale() <= 0, label + " must be a whole number.");
    }

    static void positive(BigDecimal value, String label, boolean whole) {
        nonnegative(value, label, whole);
        require(value.signum() > 0, label + " must be greater than zero.");
    }

    private static void bounds(BigDecimal lower, BigDecimal upper, String name) {
        if (lower != null) number(lower, "Lower bound for " + name);
        if (upper != null) number(upper, "Upper bound for " + name);
        require(lower == null || upper == null || lower.compareTo(upper) <= 0,
                "Lower bound exceeds upper bound for " + name + ".");
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
}
