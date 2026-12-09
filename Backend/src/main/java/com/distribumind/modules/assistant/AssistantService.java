package com.distribumind.modules.assistant;

import com.distribumind.modules.analytics.application.service.DashboardService;
import com.distribumind.modules.analytics.application.service.WorkspaceAnalytics;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.planning.application.service.PlanningService;
import com.distribumind.modules.planning.application.service.ScenarioCalculator;
import com.distribumind.modules.planning.application.service.ScenarioService;
import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.shared.integration.AiServiceClient;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AssistantService {
    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
    private static final String DEFAULT_TITLE = "New conversation";
    private static final RowMapper<Conversation> CONVERSATION = (rs, row) -> new Conversation(
            rs.getObject("id", UUID.class), rs.getString("title"), rs.getTimestamp("updated_at").toInstant());
    private final JdbcTemplate jdbc;
    private final CurrentUserFacade user;
    private final DashboardService dashboard;
    private final WorkspaceAnalytics analytics;
    private final PlanningService planning;
    private final ScenarioService scenarios;
    private final AiServiceClient ai;
    private final ObjectMapper json;
    private final AssistantQuota quota;
    private final TransactionTemplate transactions;
    private final long leaseSeconds;

    public AssistantService(JdbcTemplate jdbc, CurrentUserFacade user, DashboardService dashboard,
                            WorkspaceAnalytics analytics, PlanningService planning, ScenarioService scenarios,
                            AiServiceClient ai, ObjectMapper json, AssistantQuota quota,
                            PlatformTransactionManager transactionManager,
                            @Value("${ai.service.timeout-seconds:30}") int providerTimeoutSeconds) {
        this.jdbc = jdbc;
        this.user = user;
        this.dashboard = dashboard;
        this.analytics = analytics;
        this.planning = planning;
        this.scenarios = scenarios;
        this.ai = ai;
        this.json = json;
        this.quota = quota;
        this.transactions = new TransactionTemplate(transactionManager);
        this.leaseSeconds = Math.max(30, providerTimeoutSeconds * 2L + 30);
    }

    @Transactional(readOnly = true)
    public List<Conversation> list() {
        return jdbc.query("SELECT * FROM assistant_conversations WHERE owner_id=? AND " + VISIBLE + " ORDER BY updated_at DESC,id LIMIT 100",
                CONVERSATION, owner());
    }

    @Transactional
    public Conversation create() {
        UUID owner = owner();
        lockOwner(owner);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM assistant_conversations WHERE owner_id=?", Long.class, owner) >= 100) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Delete a conversation before starting another.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO assistant_conversations(id,owner_id,title) VALUES(?,?,?)", id, owner, DEFAULT_TITLE);
        return owned(id, owner);
    }

    @Transactional(readOnly = true)
    public History history(UUID id) {
        return readHistory(owned(id, owner()));
    }

    private History readHistory(Conversation conversation) {
        var messages = jdbc.query("""
                SELECT m.*, r.request_id,
                       CASE WHEN r.state='PROCESSING' AND r.lease_until <= clock_timestamp() THEN 'FAILED'
                            WHEN r.state='PROCESSING' AND r.attempt > 1 THEN 'RETRYING'
                            ELSE r.state END AS request_state
                FROM assistant_messages m LEFT JOIN assistant_requests r
                    ON r.user_message_id=m.id OR r.reply_message_id=m.id
                WHERE m.conversation_id=? ORDER BY coalesce(r.user_message_id,m.id),m.id
                """, (rs, row) -> new Message(rs.getLong("id"), rs.getString("speaker"), rs.getString("body"),
                rs.getBoolean("simulated"), readMetrics(rs.getString("metrics")), rs.getTimestamp("created_at").toInstant(),
                rs.getObject("request_id", UUID.class), rs.getString("request_state"), rs.getString("response_source")), conversation.id());
        return new History(conversation, messages);
    }

    @Transactional
    public Conversation rename(UUID id, String title) {
        UUID owner = owner();
        lockOwner(owner);
        owned(id, owner);
        jdbc.update("UPDATE assistant_conversations SET title=?,updated_at=now() WHERE id=? AND owner_id=?", title.strip(), id, owner);
        return owned(id, owner);
    }

    @Transactional
    public void delete(UUID id) {
        UUID owner = owner();
        lockOwner(owner);
        if (jdbc.update("DELETE FROM assistant_conversations WHERE id=? AND owner_id=?", id, owner) != 1) {
            throw new NotFoundException("Conversation not found");
        }
    }

    @Transactional(propagation = Propagation.NEVER)
    public SendResult send(UUID id, UUID requestId, String question) {
        return process(id, requestId, question, false);
    }

    @Transactional(propagation = Propagation.NEVER)
    public SendResult retry(UUID id, UUID requestId) {
        return process(id, requestId, null, true);
    }

    private SendResult process(UUID conversationId, UUID requestId, String question, boolean retry) {
        UUID owner = owner();
        Claim claim = transactions.execute(status -> claim(conversationId, owner, requestId, question, retry));
        if (claim != null) {
            try {
                LocalDate to = LocalDate.now(ZoneId.of("Africa/Cairo"));
                boolean privileged = claim.question().toLowerCase(Locale.ROOT).matches("(?s).*(scenario|what[ -]if|demand).*")
                        && currentManager(owner);
                if (privileged) transactions.executeWithoutResult(status -> {
                    lockOwner(owner);
                    owned(conversationId,owner);
                    jdbc.update("UPDATE assistant_conversations SET manager_required=true WHERE id=?",conversationId);
                });
                owned(conversationId,owner);
                var context = context(claim.question(), to.withDayOfMonth(1), to, privileged);
                owned(conversationId,owner);
                var reply = ai.assistant(Map.of("question", claim.question(), "metrics", context.metrics(),
                        "period", Map.of("from", context.from().toString(), "to", context.to().toString()),
                        "limitations", context.limitations()));
                transactions.executeWithoutResult(status ->
                        finish(conversationId, owner, requestId, claim.attempt(), reply.orElse(null), context.metrics()));
            } catch (RuntimeException failure) {
                log.warn("Assistant request could not finish: {}", failure.getClass().getSimpleName());
                transactions.executeWithoutResult(status ->
                        finish(conversationId, owner, requestId, claim.attempt(), null, List.of()));
            }
        }
        History history = transactions.execute(status -> readHistory(owned(conversationId, owner)));
        boolean failed = history.messages().stream().anyMatch(message ->
                requestId.equals(message.requestId()) && "FAILED".equals(message.requestState()));
        return new SendResult(history, failed ? "The assistant is unavailable. Your question was saved. Try again shortly." : null);
    }

    private Claim claim(UUID id, UUID owner, UUID requestId, String question, boolean retry) {
        lockOwner(owner);
        var conversation = owned(id, owner);
        var previous = jdbc.query("""
                SELECT r.state,r.attempt,m.body,r.lease_until <= clock_timestamp() AS expired
                FROM assistant_requests r JOIN assistant_messages m ON m.id=r.user_message_id
                WHERE r.conversation_id=? AND r.request_id=?
                """, (rs, row) -> new PreviousRequest(rs.getString("state"), rs.getInt("attempt"),
                rs.getString("body"), rs.getBoolean("expired")), id, requestId).stream().findFirst();
        if (previous.isPresent()) {
            var saved = previous.get();
            if (!retry && !saved.question().equals(question)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Request ID already belongs to another question.");
            }
            if (!retry || "COMPLETED".equals(saved.state()) || ("PROCESSING".equals(saved.state()) && !saved.expired())) {
                return null;
            }
            quota.reserve(owner);
            int attempt = saved.attempt() + 1;
            jdbc.update("""
                    UPDATE assistant_requests SET state='PROCESSING',attempt=?,
                        lease_until=clock_timestamp() + (? * interval '1 second')
                    WHERE conversation_id=? AND request_id=?
                    """, attempt, leaseSeconds, id, requestId);
            return new Claim(saved.question(), attempt);
        }
        if (retry) throw new NotFoundException("Assistant request not found");
        long reserved = jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM assistant_messages WHERE conversation_id=?)
                     + (SELECT count(*) FROM assistant_requests WHERE conversation_id=? AND state <> 'COMPLETED')
                """, Long.class, id, id);
        if (reserved > 98) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Start a new chat to continue.");
        }
        quota.reserve(owner);
        long messageId = insert(id, "user", question, false, null, List.of());
        jdbc.update("""
                INSERT INTO assistant_requests(conversation_id,request_id,user_message_id,state,attempt,lease_until)
                VALUES(?,?,?,'PROCESSING',1,clock_timestamp() + (? * interval '1 second'))
                """, id, requestId, messageId, leaseSeconds);
        String title = conversation.title().equals(DEFAULT_TITLE) ? titleFor(question) : conversation.title();
        jdbc.update("UPDATE assistant_conversations SET title=?,updated_at=now() WHERE id=? AND owner_id=?", title, id, owner);

        return new Claim(question, 1);
    }

    private void finish(UUID id, UUID owner, UUID requestId, int attempt,
                        AiServiceClient.AiExplanationResponse reply, List<Metric> metrics) {
        lockOwner(owner);
        if (reply != null) owned(id,owner);
        int current = jdbc.queryForObject("""
                SELECT count(*) FROM assistant_requests r JOIN assistant_conversations c ON c.id=r.conversation_id
                WHERE c.id=? AND c.owner_id=? AND r.request_id=? AND r.state='PROCESSING' AND r.attempt=?
                """, Integer.class, id, owner, requestId, attempt);
        if (current == 0) return;
        Long replyId = reply == null ? null : insert(id, "assistant", reply.explanation(), reply.simulated(), reply.source(), metrics);
        jdbc.update("UPDATE assistant_requests SET state=?,reply_message_id=? WHERE conversation_id=? AND request_id=?",
                replyId == null ? "FAILED" : "COMPLETED", replyId, id, requestId);
        jdbc.update("UPDATE assistant_conversations SET updated_at=now() WHERE id=?", id);
    }

    private record Claim(String question, int attempt) {}
    private record PreviousRequest(String state, int attempt, String question, boolean expired) {}

    private QuestionContext context(String question, LocalDate from, LocalDate to, boolean manager) {
        String normalized = question.toLowerCase(Locale.ROOT);
        if (normalized.matches("(?s).*(scenario|what[ -]if).*")) {
            if (manager) {
                var latest = scenarios.latestCalculatedForCurrentUser();
                if (latest.isPresent()) {
                    var scenario = latest.get();
                    var period = ScenarioCalculator.period(scenario.baselinePeriod());
                    var metrics = new ArrayList<Metric>();
                    scenario.metrics().stream().limit(6).forEach(metric -> {
                        metrics.add(new Metric("Baseline — " + metric.name(), metric.baselineValue(), metric.unit()));
                        metrics.add(new Metric("Assumption-based result — " + metric.name(), metric.proposedValue(), metric.unit()));
                    });
                    return new QuestionContext(period.from(), period.to(), metrics,
                            List.of("Saved results from the most recent calculated scenario owned by the user.",
                                    "Proposed results depend on user assumptions. Null values indicate unavailable estimates."));
                }
            }
            return new QuestionContext(from, to, List.of(), List.of("No authorized calculated scenario was available."));
        }

        var result = new ArrayList<Metric>();
        if (normalized.contains("demand")) {
            if (manager) {
                var rows = planning.demandPlan(from, to, 30, null);
                result.add(new Metric("Product–warehouse pairs with recorded issues",
                        rows.stream().filter(row -> row.totalDemand().signum() > 0).count(), "count"));
                result.add(new Metric("Product–warehouse pairs with invoiced units",
                        rows.stream().filter(row -> row.actualInvoicedUnits().signum() > 0).count(), "count"));
            }
            return new QuestionContext(from, to, result,
                    List.of("Issue-out movements are a demand proxy. Invoiced products are measured independently."));
        }

        var d = dashboard.summarize(from,to,null);
        if (normalized.matches("(?s).*(receiv|outstanding|collect|payment|debt).*")) {
            var report = analytics.report(from,to);
            result.add(new Metric("Current issued receivables", new java.math.BigDecimal(report.current().get("receivables").toString()), "EGP"));
        } else if (normalized.matches("(?s).*(customer|client).*") && !normalized.matches("(?s).*(sales|invoice).*")) {
            result.add(new Metric("Active customers", d.activeCustomers(), "count"));
        } else if (normalized.matches("(?s).*(stock|inventor|reorder|warehouse).*")) {
            result.add(new Metric("Current product–warehouse pairs at or below reorder level", d.lowStockItems(), "count"));
            result.add(new Metric("Active warehouses", d.activeWarehouses(), "count"));
        } else if (normalized.matches("(?s).*(deliver|vehicle|stop).*")) {
            result.add(new Metric("Delivered stops from completed plans", d.deliveredStopsInPeriod(), "count"));
            result.add(new Metric("On-time delivery rate", d.onTimeDeliveryPercent(), "percent"));
        } else if (normalized.matches("(?s).*(purchas|supplier|receipt).*")) {
            result.add(new Metric("Active suppliers", d.activeSuppliers(), "count"));
            result.add(new Metric("Current open purchase orders", d.openPurchaseOrders(), "count"));
            result.add(new Metric("Goods receipt records in period", d.goodsReceiptsInPeriod(), "count"));
        } else if (normalized.matches("(?s).*(sale|revenue|invoic|dashboard|operation|overview|kpi).*")) {
            result.add(new Metric("Invoiced sales before return credits", d.invoicedSales(), "EGP"));
            result.add(new Metric("Issued invoices", d.issuedInvoicesInPeriod(), "count"));
        }
        return new QuestionContext(from, to, result,
                List.of("Period metrics use the current month in Egypt. Some measures show the current balance.",
                        "Individual records and forecasts are outside the supplied ERP context."));
    }

    private record QuestionContext(LocalDate from, LocalDate to, List<Metric> metrics, List<String> limitations) {}

    private static String titleFor(String question) {
        String flat = question.strip().replaceAll("\\s+", " ");
        int length = flat.codePointCount(0,flat.length());
        return length <= 72 ? flat : flat.substring(0,flat.offsetByCodePoints(0,69)).stripTrailing() + "…";
    }

    private static final String VISIBLE = """
            EXISTS (SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles role ON role.id=ur.role_id
                    WHERE u.id=assistant_conversations.owner_id AND u.is_active
                    AND (role.name='MANAGER' OR (role.name='ADMIN' AND NOT manager_required)))
            """;

    private boolean currentManager(UUID owner) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
                WHERE u.id=? AND u.is_active AND r.name='MANAGER')
                """,Boolean.class,owner));
    }

    private Conversation owned(UUID id, UUID owner) {
        return jdbc.query("SELECT * FROM assistant_conversations WHERE id=? AND owner_id=? AND " + VISIBLE, CONVERSATION, id, owner)
                .stream().findFirst().orElseThrow(() -> new NotFoundException("Conversation not found"));
    }

    private UUID owner() { return user.currentUserId().orElseThrow(); }

    private void lockOwner(UUID owner) {
        jdbc.query("SELECT pg_advisory_xact_lock(48924,hashtext(?))", rs -> { }, owner.toString());
    }

    private long insert(UUID id, String speaker, String body, boolean simulated, String source, List<Metric> metrics) {
        try {
            return jdbc.queryForObject("""
                    INSERT INTO assistant_messages(conversation_id,speaker,body,simulated,response_source,metrics)
                    VALUES(?,?,?,?,?,CAST(? AS jsonb)) RETURNING id
                    """, Long.class,
                    id, speaker, body.substring(0, Math.min(body.length(),12000)), simulated, source, json.writeValueAsString(metrics));
        } catch (JsonProcessingException cause) {
            throw new IllegalStateException("Could not serialize assistant metrics", cause);
        }
    }

    private List<Metric> readMetrics(String value) {
        try { return value == null ? List.of() : json.readValue(value, new TypeReference<>() {}); }
        catch (JsonProcessingException cause) { throw new IllegalStateException("Could not read assistant metrics", cause); }
    }

    public record Metric(String name, Number value, String unit) {}
    public record Conversation(UUID id, String title, Instant updatedAt) {}
    public record Message(long id, String speaker, String body, boolean simulated, List<Metric> metrics,
                          Instant createdAt, UUID requestId, String requestState, String responseSource) {}
    public record History(Conversation conversation, List<Message> messages) {}
    public record SendResult(History history, String error) {}
}
