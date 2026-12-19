package com.distribumind.modules.finance.application.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class FinancialModels {
    private static final MathContext WORK = new MathContext(40, RoundingMode.HALF_EVEN);
    private static final BigDecimal MAX_MONEY = new BigDecimal("1000000000");
    private static final BigDecimal MAX_RESULT = new BigDecimal("1000000000000");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal YEARS = BigDecimal.valueOf(50);
    private static final BigDecimal DAY_COUNT = BigDecimal.valueOf(365);
    private static final BigDecimal SIXTEEN = BigDecimal.valueOf(16);

    public enum Mode { PRESENT_VALUE, FUTURE_VALUE, NPV, CONTRIBUTION, REQUIRED_COLLECTION }
    public enum Basis { NOMINAL, REAL }
    public enum Timing { DATED, FRACTIONAL }
    public record Entry(String label, BigDecimal amount, LocalDate date, BigDecimal years) {}
    public record Request(Mode mode, Basis basis, Timing timing, BigDecimal ratePercent,
                          LocalDate baseDate, List<Entry> entries) {}
    public record Value(String label, LocalDate date, BigDecimal years, BigDecimal amount,
                        BigDecimal factor, BigDecimal equivalent) {}
    public record Calculation(Mode mode, Basis basis, BigDecimal nominalTotal, BigDecimal equivalentTotal,
                              List<Value> values) {}
    public record EarlyRequest(Basis basis, BigDecimal amount, BigDecimal discountPercent,
                               BigDecimal ratePercent, LocalDate asOf, LocalDate early, LocalDate normal) {}
    public record EarlyResult(Basis basis, BigDecimal earlyCollection, BigDecimal normalCollection,
                              BigDecimal earlyPresentValue, BigDecimal normalPresentValue, BigDecimal benefit,
                              BigDecimal breakEvenDiscountPercent, BigDecimal impliedAnnualPercent) {}

    public Calculation calculate(Request request) {
        require(request != null && request.mode() != null && request.timing() != null && request.basis() != null,
                "Choose a model, rate basis and timing convention.");
        var entries = request.entries();
        require(entries != null && !entries.isEmpty() && entries.size() <= 100, "Enter between 1 and 100 cash flows.");
        boolean aggregate = request.mode() == Mode.NPV || request.mode() == Mode.CONTRIBUTION;
        require(aggregate || entries.size() == 1, "This model requires exactly one amount.");
        BigDecimal rateLog = rateLog(request.ratePercent());
        var values = new ArrayList<Value>();
        BigDecimal nominal = BigDecimal.ZERO;
        BigDecimal equivalent = BigDecimal.ZERO;
        for (var entry : entries) {
            require(entry != null && entry.label() != null && !entry.label().isBlank() && entry.label().length() <= 80,
                    "Enter a label of at most 80 characters for each amount.");
            moneyInput(entry.amount());
            require(aggregate || entry.amount().signum() >= 0, "This model requires a nonnegative amount.");
            BigDecimal years = switch (request.timing()) {
                case DATED -> {
                    require(entry.years() == null, "Use dates throughout a dated scenario.");
                    yield yearsBetween(request.baseDate(), entry.date());
                }
                case FRACTIONAL -> {
                    require(entry.date() == null && request.baseDate() == null, "Use explicit years throughout a fractional scenario.");
                    yield input(entry.years(), BigDecimal.ZERO, YEARS, "Years");
                }
            };
            boolean forward = request.mode() == Mode.FUTURE_VALUE || request.mode() == Mode.REQUIRED_COLLECTION;
            BigDecimal factor = exp(rateLog.multiply(forward ? years : years.negate(), WORK));
            BigDecimal value = entry.amount().multiply(factor, WORK);
            limit(value);
            nominal = nominal.add(entry.amount());
            equivalent = equivalent.add(value);
            values.add(new Value(entry.label().strip(), entry.date(), years.setScale(8, RoundingMode.HALF_UP),
                    entry.amount(), factor.setScale(10, RoundingMode.HALF_UP), cents(value)));
        }
        limit(equivalent);
        return new Calculation(request.mode(), request.basis(), cents(nominal), cents(equivalent), List.copyOf(values));
    }

    public EarlyResult early(EarlyRequest request) {
        require(request != null && request.basis() != null, "Choose a rate basis.");
        moneyInput(request.amount());
        require(request.amount().signum() > 0, "Invoice amount must be positive.");
        BigDecimal discount = input(request.discountPercent(), BigDecimal.ZERO, new BigDecimal("99.99"), "Discount");
        BigDecimal rateLog = rateLog(request.ratePercent());
        BigDecimal earlyYears = yearsBetween(request.asOf(), request.early());
        BigDecimal normalYears = yearsBetween(request.asOf(), request.normal());
        require(normalYears.compareTo(earlyYears) > 0, "Early collection must precede normal collection.");
        BigDecimal delta = normalYears.subtract(earlyYears, WORK);
        BigDecimal netFactor = BigDecimal.ONE.subtract(discount.divide(HUNDRED));
        BigDecimal earlyAmount = request.amount().multiply(netFactor);
        BigDecimal earlyPv = earlyAmount.multiply(exp(rateLog.multiply(earlyYears.negate(), WORK)), WORK);
        BigDecimal normalPv = request.amount().multiply(exp(rateLog.multiply(normalYears.negate(), WORK)), WORK);
        limit(earlyPv);
        limit(normalPv);
        BigDecimal breakEven = BigDecimal.ONE.subtract(exp(rateLog.multiply(delta.negate(), WORK))).multiply(HUNDRED);
        BigDecimal impliedExponent = log(netFactor).negate().divide(delta, WORK);
        BigDecimal implied = impliedExponent.compareTo(BigDecimal.valueOf(20)) > 0 ? null
                : cents(exp(impliedExponent).subtract(BigDecimal.ONE).multiply(HUNDRED));
        return new EarlyResult(request.basis(), cents(earlyAmount), cents(request.amount()), cents(earlyPv),
                cents(normalPv), cents(earlyPv.subtract(normalPv)), cents(breakEven), implied);
    }

    private static BigDecimal yearsBetween(LocalDate base, LocalDate date) {
        require(base != null && date != null && base.getYear() >= 1900 && date.getYear() <= 2200
                        && !date.isBefore(base), "Enter valid dates on or after the valuation date.");
        BigDecimal years = BigDecimal.valueOf(ChronoUnit.DAYS.between(base, date)).divide(DAY_COUNT, WORK);
        require(years.compareTo(YEARS) <= 0, "Cash flows must fall within 50 ACT/365F years.");
        return years;
    }

    private static BigDecimal rateLog(BigDecimal value) {
        BigDecimal rate = input(value, BigDecimal.valueOf(-99), BigDecimal.valueOf(500), "Annual effective rate");
        return log(BigDecimal.ONE.add(rate.divide(HUNDRED)));
    }

    // Four square roots bring supported bases close enough to one for the atanh series.
    private static BigDecimal log(BigDecimal value) {
        BigDecimal root = value;
        for (int i = 0; i < 4; i++) root = root.sqrt(WORK);
        BigDecimal x = root.subtract(BigDecimal.ONE).divide(root.add(BigDecimal.ONE), WORK);
        BigDecimal x2 = x.multiply(x, WORK);
        BigDecimal term = x;
        BigDecimal sum = x;
        for (int i = 3; i <= 65; i += 2) {
            term = term.multiply(x2, WORK);
            sum = sum.add(term.divide(BigDecimal.valueOf(i), WORK), WORK);
        }
        return sum.multiply(SIXTEEN.multiply(BigDecimal.valueOf(2)), WORK);
    }

    private static BigDecimal exp(BigDecimal exponent) {
        BigDecimal x = exponent.divide(BigDecimal.valueOf(256), WORK);
        BigDecimal term = BigDecimal.ONE;
        BigDecimal sum = term;
        for (int i = 1; i <= 64; i++) {
            term = term.multiply(x, WORK).divide(BigDecimal.valueOf(i), WORK);
            sum = sum.add(term, WORK);
        }
        for (int i = 0; i < 8; i++) sum = sum.multiply(sum, WORK);
        return sum;
    }

    private static BigDecimal input(BigDecimal value, BigDecimal min, BigDecimal max, String name) {
        require(value != null && value.scale() >= -9 && value.scale() <= 8
                        && value.compareTo(min) >= 0 && value.compareTo(max) <= 0,
                name + " must be between " + min.toPlainString() + " and " + max.toPlainString()
                        + " with at most eight decimal places.");
        return value;
    }

    private static void moneyInput(BigDecimal value) {
        input(value, MAX_MONEY.negate(), MAX_MONEY, "Amount");
        require(value.stripTrailingZeros().scale() <= 2, "Enter monetary amounts to the nearest piastre.");
    }

    private static void limit(BigDecimal value) {
        require(value.abs().compareTo(MAX_RESULT) <= 0, "This scenario exceeds the supported result of EGP 1 trillion.");
    }

    private static BigDecimal cents(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
}
