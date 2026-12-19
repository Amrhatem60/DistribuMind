package com.distribumind.modules.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class MockOtpModeTest {
    private static final String DEMO_URL = "jdbc:postgresql://127.0.0.1:55492/academic_demo";
    private final JdbcTemplate database = mock(JdbcTemplate.class);

    @Test
    void requiresExplicitPersistentDemoOptIn() {
        var mode = new MockOtpMode(true, false, "phase-e-preview", "127.0.0.1", 18892, DEMO_URL, database);
        assertThatThrownBy(() -> mode.run(null)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(database);
    }

    @Test
    void rejectsOptInOutsidePreviewLoopbackOrWithMismatchedDatabase() {
        for (var candidate : new MockOtpMode[]{
                new MockOtpMode(true, true, "production", "127.0.0.1", 18892, DEMO_URL, database),
                new MockOtpMode(true, true, "phase-e-preview", "0.0.0.0", 18892, DEMO_URL, database),
                new MockOtpMode(true, true, "phase-e-preview", "127.0.0.1", 18892,
                        "jdbc:postgresql://127.0.0.1:55492/other_demo", database)}) {
            assertThatThrownBy(() -> candidate.run(null)).isInstanceOf(IllegalStateException.class);
        }
        verifyNoInteractions(database);
    }

    @Test
    void productionDefaultNeverEnablesMockOtp() throws Exception {
        var mode = new MockOtpMode(false, false, "production", "127.0.0.1", 18892, DEMO_URL, database);
        mode.run(null);
        assertThat(mode.enabled()).isFalse();
        verifyNoInteractions(database);
    }
}
