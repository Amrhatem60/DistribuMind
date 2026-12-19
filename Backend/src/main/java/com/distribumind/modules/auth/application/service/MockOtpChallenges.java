package com.distribumind.modules.auth.application.service;

import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.springframework.http.HttpStatus.*;

@Service
public class MockOtpChallenges {
    private static final int EXPIRY = 180;
    private static final int COOLDOWN = 30;
    private static final int MAX_ATTEMPTS = 5;
    private static final int MAX_SENDS = 5;
    private static final int WINDOW = 900;
    private static final int MAX_IDENTITIES = 2000;

    public enum Purpose { LOGIN, REGISTER }
    public record Delivery(UUID challengeId, String mockCode, int expiresIn, int resendAfter) {
        @Override public String toString() { return "Delivery[challenge redacted]"; }
    }
    private record Key(String identity, Purpose purpose) {}
    private record Ticket(String identity, Instant expiresAt) {}
    private record Quota(int sends, Instant starts) {}

    private static final class Challenge {
        final Key key;
        final UUID id = UUID.randomUUID();
        final Instant issued;
        final byte[] digest;
        int attempts;

        Challenge(Key key, Instant issued, String code) {
            this.key = key;
            this.issued = issued;
            this.digest = digest(id, code);
        }
    }

    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final Map<Key, Challenge> byIdentity = new HashMap<>();
    private final Map<UUID, Challenge> byId = new HashMap<>();
    private final Map<String, Quota> quotas = new HashMap<>();
    private final Map<UUID, Ticket> tickets = new HashMap<>();

    public MockOtpChallenges() {
        this(Clock.systemUTC());
    }

    MockOtpChallenges(Clock clock) {
        this.clock = clock;
    }

    public synchronized Delivery issue(String input, Purpose purpose) {
        Instant now = clock.instant();
        Key key = new Key(OtpIdentity.normalize(input), Objects.requireNonNull(purpose));
        byIdentity.values().removeIf(value -> {
            if (now.isBefore(value.issued.plusSeconds(EXPIRY))) return false;
            byId.remove(value.id);
            return true;
        });
        quotas.values().removeIf(quota -> !now.isBefore(quota.starts.plusSeconds(WINDOW)));
        tickets.values().removeIf(ticket -> !now.isBefore(ticket.expiresAt));
        Challenge previous = byIdentity.get(key);
        Quota quota = quotas.getOrDefault(key.identity, new Quota(0, now));
        if (quota.sends >= MAX_SENDS || previous != null && now.isBefore(previous.issued.plusSeconds(COOLDOWN))
                || quotas.size() >= MAX_IDENTITIES && !quotas.containsKey(key.identity)) {
            throw new ResponseStatusException(TOO_MANY_REQUESTS, "Please wait before requesting another code.");
        }
        String code = String.format(Locale.ROOT, "%04d", random.nextInt(10_000));
        Challenge challenge = new Challenge(key, now, code);
        if (previous != null) byId.remove(previous.id);
        byIdentity.put(key, challenge);
        byId.put(challenge.id, challenge);
        quotas.put(key.identity, new Quota(quota.sends + 1, quota.starts));
        return new Delivery(challenge.id, code, EXPIRY, COOLDOWN);
    }

    public synchronized String verify(UUID id, Purpose purpose, String code) {
        Challenge challenge = byId.get(id);
        if (challenge == null || challenge.key.purpose != purpose
                || !clock.instant().isBefore(challenge.issued.plusSeconds(EXPIRY))) throw invalid();
        challenge.attempts++;
        boolean correct = MessageDigest.isEqual(challenge.digest, digest(id, code));
        if (correct || challenge.attempts >= MAX_ATTEMPTS) byId.remove(id);
        if (!correct) throw invalid();
        return challenge.key.identity;
    }

    public synchronized UUID verifyRegistration(UUID id, String code) {
        String identity = verify(id, Purpose.REGISTER, code);
        UUID ticket = UUID.randomUUID();
        tickets.put(ticket, new Ticket(identity, clock.instant().plusSeconds(EXPIRY)));
        return ticket;
    }

    public synchronized String redeem(UUID id) {
        Ticket ticket = tickets.remove(id);
        if (ticket == null || !clock.instant().isBefore(ticket.expiresAt)) throw invalid();
        return ticket.identity;
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(UNAUTHORIZED, "Code or registration session is invalid or expired.");
    }

    private static byte[] digest(UUID id, String code) {
        try {
            return MessageDigest.getInstance("SHA-256").digest((id + ":" + code).getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
