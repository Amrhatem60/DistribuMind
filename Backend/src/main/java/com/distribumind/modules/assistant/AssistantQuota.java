package com.distribumind.modules.assistant;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AssistantQuota {
    private final JdbcTemplate jdbc;
    private final int limit;
    private final int windowSeconds;
    private final int retentionSeconds;

    public AssistantQuota(JdbcTemplate jdbc,
                          @Value("${ai.assistant.request-limit:6}") int limit,
                          @Value("${ai.assistant.window-seconds:60}") int windowSeconds,
                          @Value("${ai.assistant.retention-seconds:86400}") int retentionSeconds) {
        if (limit < 1 || windowSeconds < 1 || retentionSeconds < windowSeconds) {
            throw new IllegalArgumentException("Assistant quota requires a positive limit and retention at least as long as its window.");
        }
        this.jdbc = jdbc;
        this.limit = limit;
        this.windowSeconds = windowSeconds;
        this.retentionSeconds = retentionSeconds;
    }

    // The caller holds the owner's transaction-scoped lock while reserving quota.
    void reserve(UUID owner) {
        var quota = jdbc.query("""
                SELECT ceil(extract(epoch FROM started_at + (? * interval '1 second') - statement_timestamp()))
                FROM assistant_usage_events
                WHERE user_id=? AND started_at > statement_timestamp() - (? * interval '1 second')
                ORDER BY started_at DESC OFFSET ? LIMIT 1
                """, (rs, row) -> rs.getLong(1), windowSeconds, owner, windowSeconds, limit-1);
        if (!quota.isEmpty()) throw new RateLimited(Math.max(1, quota.get(0)));
        jdbc.update("INSERT INTO assistant_usage_events(user_id) VALUES(?)", owner);
    }

    @Scheduled(fixedDelay = 3600000, initialDelayString = "${app.maintenance.prune-initial-delay-ms:3600000}")
    void prune() {
        jdbc.update("""
                DELETE FROM assistant_usage_events
                WHERE started_at < now() - (? * interval '1 second')
                """, retentionSeconds);
    }

    public static final class RateLimited extends ResponseStatusException {
        private final HttpHeaders headers = new HttpHeaders();

        RateLimited(long seconds) {
            super(HttpStatus.TOO_MANY_REQUESTS, "Assistant limit reached. Try again in " + seconds + " seconds.");
            headers.set(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
        }

        @Override
        public HttpHeaders getHeaders() { return headers; }
    }
}
