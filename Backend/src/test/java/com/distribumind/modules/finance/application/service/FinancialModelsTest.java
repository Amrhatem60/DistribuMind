package com.distribumind.modules.finance.application.service;

import static com.distribumind.modules.finance.application.service.FinancialModels.Basis.NOMINAL;
import static com.distribumind.modules.finance.application.service.FinancialModels.Mode.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.distribumind.modules.finance.application.service.FinancialModels.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class FinancialModelsTest {
    private final FinancialModels engine = new FinancialModels();
    private static final LocalDate BASE = LocalDate.of(2024, 1, 1);

    @Test
    void illustratesExactHalfYearContribution() {
        var result = fraction(CONTRIBUTION, "25", entry("100000", "0.5"), entry("-90000", "0"));
        assertThat(result.nominalTotal()).isEqualByComparingTo("10000");
        assertThat(result.values().get(0).equivalent()).isEqualByComparingTo("89442.72");
        assertThat(result.equivalentTotal()).isEqualByComparingTo("-557.28");
    }

    @Test
    void discountsAndCompoundsWithSignedRates() {
        assertThat(fraction(PRESENT_VALUE, "25", entry("125", "1")).equivalentTotal()).isEqualByComparingTo("100");
        assertThat(fraction(FUTURE_VALUE, "25", entry("100", "1")).equivalentTotal()).isEqualByComparingTo("125");
        assertThat(fraction(REQUIRED_COLLECTION, "-20", entry("100", "1")).equivalentTotal()).isEqualByComparingTo("80");
        assertThat(fraction(PRESENT_VALUE, "0", entry("100.01", "40")).equivalentTotal()).isEqualByComparingTo("100.01");
        assertThat(fraction(PRESENT_VALUE, "-20", entry("100", "1")).equivalentTotal()).isEqualByComparingTo("125");
    }

    @Test
    void discountsDatedCashFlowsUsingActualDaysOver365AcrossLeapYear() {
        var result = engine.calculate(new Request(NPV, NOMINAL, Timing.DATED, bd("10"), BASE, List.of(
                new Entry("Today", bd("-90"), BASE, null), new Entry("Collection", bd("110"), BASE.plusDays(365), null))));
        assertThat(result.equivalentTotal()).isEqualByComparingTo("10");
        var leap = new Entry("Collection", bd("110"), BASE.plusYears(1), null);
        var later = engine.calculate(new Request(PRESENT_VALUE, NOMINAL, Timing.DATED, bd("10"), BASE, List.of(leap)));
        assertThat(later.equivalentTotal()).isEqualByComparingTo("99.97");
    }

    @Test
    void comparesEarlyCollectionAndBreakEven() {
        var result = engine.early(new EarlyRequest(NOMINAL, bd("125"), bd("20"), bd("25"), BASE, BASE, BASE.plusDays(365)));
        assertThat(result.earlyPresentValue()).isEqualByComparingTo("100");
        assertThat(result.benefit()).isEqualByComparingTo("0");
        assertThat(result.breakEvenDiscountPercent()).isEqualByComparingTo("20");
        assertThat(result.impliedAnnualPercent()).isEqualByComparingTo("25");
    }

    @Test
    void rejectsInvalidRateDatesAndTiming() {
        assertThatIllegalArgumentException().isThrownBy(() -> fraction(PRESENT_VALUE, "-100", entry("100", "1")));
        assertThatIllegalArgumentException().isThrownBy(() -> fraction(NPV, "10", entry("100", "-1")));
        assertThatIllegalArgumentException().isThrownBy(() -> engine.calculate(new Request(PRESENT_VALUE, NOMINAL,
                Timing.DATED, bd("10"), BASE, List.of(new Entry("Collection", bd("110"), BASE.minusDays(1), null)))));
        assertThatIllegalArgumentException().isThrownBy(() -> engine.early(new EarlyRequest(NOMINAL, bd("125"),
                bd("20"), bd("25"), BASE, BASE, BASE)));
    }

    private Calculation fraction(Mode mode, String rate, Entry... entries) {
        return engine.calculate(new Request(mode, NOMINAL, Timing.FRACTIONAL, bd(rate), null, List.of(entries)));
    }

    private static Entry entry(String amount, String years) {
        return new Entry("Cash flow", bd(amount), null, bd(years));
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }
}
