package com.distribumind.modules.auth.application.service;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static com.distribumind.modules.auth.application.service.MockOtpChallenges.Purpose.*;
import static org.junit.jupiter.api.Assertions.*;

class MockOtpChallengesTest {
    private final AdjustableClock clock = new AdjustableClock();
    private final MockOtpChallenges challenges = new MockOtpChallenges(clock);

    @Test
    void consumesSuccessfulLoginAndSeparatesRegistration() {
        var issued = challenges.issue("DEMO@example.test", LOGIN);
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> challenges.verifyRegistration(issued.challengeId(), issued.mockCode())).getStatusCode().value());
        assertEquals("demo@example.test", challenges.verify(issued.challengeId(), LOGIN, issued.mockCode()));
        assertThrows(ResponseStatusException.class, () -> challenges.verify(issued.challengeId(), LOGIN, issued.mockCode()));
    }

    @Test
    void expiresCodesAndMakesReplacementSingleUse() {
        var first = challenges.issue("+20 101 234 5678", REGISTER);
        assertEquals(429, assertThrows(ResponseStatusException.class,
                () -> challenges.issue("+201012345678", REGISTER)).getStatusCode().value());
        clock.advance(31);
        var next = challenges.issue("+201012345678", REGISTER);
        assertThrows(ResponseStatusException.class, () -> challenges.verifyRegistration(first.challengeId(), first.mockCode()));
        var ticket = challenges.verifyRegistration(next.challengeId(), next.mockCode());
        assertEquals("+201012345678", challenges.redeem(ticket));
        assertThrows(ResponseStatusException.class, () -> challenges.redeem(ticket));
        var expiring = challenges.issue("other@example.test", LOGIN);
        clock.advance(180);
        assertThrows(ResponseStatusException.class, () -> challenges.verify(expiring.challengeId(), LOGIN, expiring.mockCode()));
    }

    @Test
    void locksChallengeAfterFiveInvalidGuesses() {
        var issued = challenges.issue("demo@example.test", LOGIN);
        String wrong = issued.mockCode().equals("1234") ? "2345" : "1234";
        for (int i = 0; i < 5; i++) {
            assertThrows(ResponseStatusException.class, () -> challenges.verify(issued.challengeId(), LOGIN, wrong));
        }
        assertThrows(ResponseStatusException.class, () -> challenges.verify(issued.challengeId(), LOGIN, issued.mockCode()));
    }

    private static final class AdjustableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(long seconds) { now = now.plusSeconds(seconds); }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
        @Override public Instant instant() { return now; }
    }
}
