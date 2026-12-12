package com.distribumind.modules.auth.application.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class RegistrationThrottle {
    private final JdbcTemplate jdbc;
    private final int limit;
    private final int windowSeconds;
    private final String signingSecret;

    public RegistrationThrottle(JdbcTemplate jdbc, @Value("${registration.limit:30}") int limit,
                                @Value("${registration.window-seconds:600}") int windowSeconds,
                                @Value("${jwt.secret}") String signingSecret) {
        if (limit < 1 || windowSeconds < 1 || windowSeconds > 86400) {
            throw new IllegalArgumentException("Registration quota requires a positive limit and a window of at most one day.");
        }
        this.jdbc = jdbc;
        this.limit = limit;
        this.windowSeconds = windowSeconds;
        this.signingSecret = signingSecret;
    }

    public void check(String networkPeer) {
        String key = hash(networkPeer);
        Integer retry = jdbc.query("""
                WITH slot AS (
                    SELECT floor(extract(epoch FROM statement_timestamp()) / ?) * ? AS start_epoch
                ), reserved AS (
                    INSERT INTO registration_rate_windows(source_key,window_start,attempts)
                    SELECT ?,to_timestamp(start_epoch),1 FROM slot
                    ON CONFLICT (source_key,window_start) DO UPDATE
                    SET attempts=registration_rate_windows.attempts+1
                    WHERE registration_rate_windows.attempts < ?
                    RETURNING 1
                )
                SELECT CASE WHEN EXISTS(SELECT 1 FROM reserved) THEN 0
                    ELSE greatest(1, ceil(start_epoch + ? - extract(epoch FROM statement_timestamp()))) END AS wait
                FROM slot
                """, rs -> rs.next() ? rs.getInt("wait") : null,
                windowSeconds, windowSeconds, key, limit, windowSeconds);
        if (retry != null && retry > 0) throw new Limited(retry);
    }

    @Scheduled(fixedDelay = 3600000, initialDelayString = "${app.maintenance.prune-initial-delay-ms:3600000}")
    void prune() {
        jdbc.update("DELETE FROM registration_rate_windows WHERE window_start < now() - interval '2 days'");
    }

    private String hash(String peer) {
        try {
            byte[] input = ("registration:" + peer + ":" + signingSecret).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 is not available", failure);
        }
    }

    public static final class Limited extends ResponseStatusException {
        private final HttpHeaders headers = new HttpHeaders();

        Limited(int seconds) {
            super(HttpStatus.TOO_MANY_REQUESTS, "Registration limit reached. Try again in " + seconds + " seconds.");
            headers.set(HttpHeaders.RETRY_AFTER, Integer.toString(seconds));
        }

        @Override
        public HttpHeaders getHeaders() { return headers; }
    }
}
