package com.distribumind.modules.analytics.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReceivableAgingTest {
    @ParameterizedTest
    @CsvSource({"-1,Current", "0,Current", "1,1–30", "30,1–30", "31,31–60", "60,31–60",
                "61,61–90", "90,61–90", "91,91+"})
    void placesDueDatesInOneAgeRange(long overdueDays, String label) {
        assertThat(BusinessIntelligence.ageBucket(overdueDays)).isEqualTo(label);
    }
}
