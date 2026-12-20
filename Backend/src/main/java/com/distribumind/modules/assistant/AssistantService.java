package com.distribumind.modules.assistant;

import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.shared.integration.AiServiceClient;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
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
    private static final java.util.Set<String> PUBLIC_MEASURE_NAMES = java.util.Set.of(
            "Net invoiced sales", "Posted credit notes", "Recorded COGS", "Gross contribution",
            "Gross contribution margin", "Entries missing cost evidence", "Outstanding receivables",
            "Overdue receivables", "Recorded receipts", "Currently allocated", "Currently unapplied",
            "Recorded carrying value", "Low-stock positions", "Open purchase orders", "Net accepted receipt value",
            "Delivered stops in completed plans", "On-time delivery rate", "Outstanding stops by planned date",
            "Collection present value", "Annual effective rate", "Collection horizon", "Future collection",
            "Discounted economic contribution", "Nominal contribution", "Early collection PV",
            "Normal collection PV", "Break-even discount", "Optimal transportation cost", "Feasible baseline cost", "Verified savings");
    private static final RowMapper<Conversation> CONVERSATION = (rs, row) -> new Conversation(
            rs.getObject("id", UUID.class), rs.getString("title"), rs.getTimestamp("updated_at").toInstant());
    private final JdbcTemplate jdbc;
    private final CurrentUserFacade user;
    private final AssistantQueries queries;
    private final AiServiceClient ai;
    private final ObjectMapper json;
    private final AssistantQuota quota;
    private final TransactionTemplate transactions;
    private final long leaseSeconds;

    public AssistantService(JdbcTemplate jdbc, CurrentUserFacade user, AssistantQueries queries,
                            AiServiceClient ai, ObjectMapper json, AssistantQuota quota,
                            PlatformTransactionManager transactionManager,
                            @Value("${ai.service.timeout-seconds:30}") int providerTimeoutSeconds) {
        this.jdbc = jdbc;
        this.user = user;
        this.queries = queries;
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
                rs.getObject("request_id", UUID.class), rs.getString("request_state"), rs.getString("response_source"),
                readAnalysis(rs.getString("metrics"))), conversation.id());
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
                var answer = prepare(conversationId, owner, requestId, claim.question());
                transactions.executeWithoutResult(status ->
                        finish(conversationId, owner, requestId, claim.attempt(), answer));
            } catch (RuntimeException failure) {
                log.warn("Assistant request could not finish: {}", failure.getClass().getSimpleName());
                transactions.executeWithoutResult(status ->
                        finish(conversationId, owner, requestId, claim.attempt(), null));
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
        long messageId = insert(id, "user", question, false, null, Map.of("accessScope", scopeStamp(owner)));
        jdbc.update("""
                INSERT INTO assistant_requests(conversation_id,request_id,user_message_id,state,attempt,lease_until)
                VALUES(?,?,?,'PROCESSING',1,clock_timestamp() + (? * interval '1 second'))
                """, id, requestId, messageId, leaseSeconds);
        String title = conversation.title().equals(DEFAULT_TITLE) ? titleFor(question) : conversation.title();
        jdbc.update("UPDATE assistant_conversations SET title=?,updated_at=now() WHERE id=? AND owner_id=?", title, id, owner);

        return new Claim(question, 1);
    }

    private void finish(UUID id, UUID owner, UUID requestId, int attempt, Answer answer) {
        var reply = answer == null ? null : answer.reply();
        lockOwner(owner);
        if (reply != null) owned(id,owner);
        int current = jdbc.queryForObject("""
                SELECT count(*) FROM assistant_requests r JOIN assistant_conversations c ON c.id=r.conversation_id
                WHERE c.id=? AND c.owner_id=? AND r.request_id=? AND r.state='PROCESSING' AND r.attempt=?
                """, Integer.class, id, owner, requestId, attempt);
        if (current == 0) return;
        Long replyId = reply == null ? null : insert(id, "assistant", reply.explanation(), reply.simulated(), reply.source(),
                answer.analysis() == null ? answer.metrics()
                        : new StoredFacts(answer.metrics(), answer.analysis(), answer.followUp()));
        jdbc.update("UPDATE assistant_requests SET state=?,reply_message_id=? WHERE conversation_id=? AND request_id=?",
                replyId == null ? "FAILED" : "COMPLETED", replyId, id, requestId);
        jdbc.update("UPDATE assistant_conversations SET updated_at=now() WHERE id=?", id);
    }

    private record Claim(String question, int attempt) {}
    private record PreviousRequest(String state, int attempt, String question, boolean expired) {}

    private Answer prepare(UUID conversation, UUID owner, UUID requestId, String rawQuestion) {
        var today = LocalDate.now(ZoneId.of("Africa/Cairo"));
        AssistantQuestion question;
        try {
            question = AssistantQuestion.parse(rawQuestion, today);
        } catch (IllegalArgumentException | java.time.DateTimeException invalid) {
            return local("Enter a valid filter, date range, or calculation input.");
        }
        var roles = liveRoles(owner);
        boolean manager = AssistantAccessPolicy.global(roles);
        boolean enterprise = manager || AssistantAccessPolicy.finance(roles, question.intent());
        boolean credit = question.intent() == AssistantQuestion.Intent.CUSTOMER_CREDITS;
        if (!AssistantAccessPolicy.allows(roles, question.intent())) {
            return local(question.language().equals("ar") ? "دورك الحالي لا يسمح بعرض هذه البيانات."
                    : "Your assigned role does not grant access to this business data.");
        }
        if (credit && !roles.contains("FINANCE") && !roles.contains("SUPER_ADMIN")) {
            return local("Customer credit-note balances require the Finance role in addition to Assistant access.");
        }
        if (question.intent() == AssistantQuestion.Intent.FORECAST_FOLLOWUP ||
                question.intent() == AssistantQuestion.Intent.OPTIMIZATION_FOLLOWUP) {
            boolean forecast = question.intent()==AssistantQuestion.Intent.FORECAST_FOLLOWUP;
            var previous = forecastFollowUp(conversation, requestId);
            if (previous == null) return local(forecast ? question.language().equals("ar")
                    ? "حدد المنتج والمخزن ومدة التوقع أولاً." : "Ask for a product forecast first, or include the product and horizon."
                    : question.language().equals("ar") ? "نفذ سيناريو تحسين مدعوم أولاً في هذه المحادثة."
                    : "Run a supported optimization scenario in this conversation first.");
            var prior = AssistantQuestion.parse(previous, today);
            if (forecast && prior.intent()!=AssistantQuestion.Intent.FORECAST) return local("Ask for a product forecast first.");
            if (!forecast && !java.util.Set.of(AssistantQuestion.Intent.OPTIMIZATION,AssistantQuestion.Intent.TRANSPORT,
                    AssistantQuestion.Intent.EMBEDDED_OPTIMIZATION,AssistantQuestion.Intent.PROCUREMENT_OPTIMIZATION).contains(prior.intent())) return local("Run a supported optimization scenario first.");
            question = new AssistantQuestion(prior.intent(), question.language(), prior.from(), prior.to(), prior.filters(), prior.text());
        }
        if (!AssistantAccessPolicy.allows(roles, question.intent())) return local("Your assigned role does not grant access to this business data.");
        boolean scoped = AssistantAccessPolicy.scoped(roles, question.intent());
        boolean protectedFacts = manager && AssistantQueries.protectedFacts(question);
        markAccess(conversation, owner, requestId, protectedFacts, manager && AssistantQueries.managerOnly(question), credit);
        AssistantQueries.Context context;
        try {
            owned(conversation, owner);
            context = scoped ? queries.scopedQuery(question,owner) : queries.query(question, enterprise, manager);
        } catch (IllegalArgumentException invalid) {
            return local(invalid.getMessage());
        } catch (NotFoundException | org.springframework.security.access.AccessDeniedException invalid) {
            return local(question.language().equals("ar") ? "السجل أو النطاق غير متاح." : "Record or scope unavailable.");
        } catch (com.distribumind.shared.exception.ConflictException invalid) {
            return local(invalid.getMessage());
        }
        if (context.metrics().isEmpty() && context.analysis() == null) {
            return local(question.language().equals("ar")
                    ? "لا تتوفر بيانات معتمدة للإجابة عن هذا السؤال. راجع الفلاتر أو اختر موضوعًا مدعومًا.\n\n" + context.limitation()
                    : context.limitation());
        }
        owned(conversation, owner);
        if (question.intent() == AssistantQuestion.Intent.STOCK_ALERTS && enterprise) {
            String language = question.language();
            String response = language.equals("ar")
                    ? "هذه حالة المخزون الحالية ضمن النطاق المصرح به. الأرقام الأولى هي أعداد أرصدة المنتجات بالمخازن، وتليها أمثلة على الكميات المتاحة للأصناف التي تحتاج مراجعة. افتح حالة المخزون لمراجعة القائمة الكاملة، وتحقق من الكمية المتاحة قبل طلب شراء أو تحويل. أي توصية تحتاج مراجعة بشرية."
                    : "Current authorized stock health is shown below. The first measures count product–warehouse balances, followed by up to five alert positions and their available quantities. Open Stock health for the complete list and review availability before requesting purchasing or redistribution. Decisions require human review.";
            return new Answer(new AiServiceClient.AiExplanationResponse(response + "\n\n" + provenance(context, language), false, "local"), context.metrics(), context.analysis(), context.followUp());
        }
        // Send a canonical intent and anonymous numerical facts. Identifiers, labels and the raw question stay in Java.
        var facts = new java.util.ArrayList<Metric>();
        for (var metric : context.metrics().stream().filter(value -> value.value() != null || context.analysis() == null).limit(12).toList()) {
            String name = PUBLIC_MEASURE_NAMES.contains(metric.name()) ? metric.name() : "Authorized measure " + (facts.size() + 1);
            facts.add(new Metric(name, metric.value(), safeUnit(metric.unit())));
        }
        var payload = Map.of("question", question.intent().name(), "response_language", question.language(), "grounded", true,
                "metrics", facts, "period", Map.of("from", context.from().toString(), "to", context.to().toString()),
                "limitations", List.of("Exact figures and reporting definitions are rendered locally."));
        String language = question.language();
        var reply = facts.isEmpty() ? java.util.Optional.<AiServiceClient.AiExplanationResponse>empty() : ai.assistant(payload);
        boolean legacyAdminStock = !enterprise && !scoped && context.analysis() == null &&
                (question.intent() == AssistantQuestion.Intent.INVENTORY || question.intent() == AssistantQuestion.Intent.STOCK_ALERTS);
        if (reply.isEmpty() && legacyAdminStock) return new Answer(null,List.of(),null,null);
        var safe = reply.filter(AssistantService::safeExplanation)
                .orElseGet(() -> new AiServiceClient.AiExplanationResponse(language.equals("ar")
                        ? "هذه النتائج المحسوبة من البيانات المعتمدة. راجع النطاق والقيود قبل اتخاذ القرار."
                        : "These results come from the authorized records and calculations. Review the scope and limitations before acting.", false, "local"));
        if (context.analysis() != null && "SERVICE_UNAVAILABLE".equals(context.analysis().status())) {
            safe = new AiServiceClient.AiExplanationResponse(language.equals("ar")
                    ? "خدمة التوقعات غير متاحة مؤقتاً." : "Forecasting is temporarily unavailable.", false, "local");
        }
        return new Answer(new AiServiceClient.AiExplanationResponse(safe.explanation() + "\n\n" + provenance(context,language),
                safe.simulated(),safe.source()), context.metrics(), context.analysis(), context.followUp());
    }

    static boolean safeExplanation(AiServiceClient.AiExplanationResponse reply) {
        String text = reply.explanation();
        if (text == null || text.isBlank() || text.length() > 1200
                || text.codePoints().anyMatch(c -> Character.isDigit(c) || Character.getType(c) == Character.OTHER_NUMBER)
                || text.matches("(?is).*(?:https?://|[<>]|javascript:|www\\.).*")) return false;
        return "simulated".equals(reply.source()) || java.util.Set.of(
                "Review the verified figures together with their reporting scope.",
                "Review data coverage before comparing the verified figures.",
                "Compare the verified alternatives using the supplied assumptions.",
                "راجع الأرقام المعتمدة مع نطاق التقرير.",
                "راجع تغطية البيانات قبل مقارنة الأرقام المعتمدة.",
                "قارن البدائل المعتمدة باستخدام الافتراضات المحددة.").contains(text);
    }

    private String forecastFollowUp(UUID conversation, UUID requestId) {
        return jdbc.query("""
                SELECT m.metrics->>'followUp' AS follow_up
                FROM assistant_requests previous JOIN assistant_messages m ON m.id=previous.reply_message_id
                JOIN assistant_requests current ON current.conversation_id=previous.conversation_id AND current.request_id=?
                WHERE previous.conversation_id=? AND previous.user_message_id < current.user_message_id
                ORDER BY previous.user_message_id DESC LIMIT 1
                """, (rs,i)->rs.getString("follow_up"),requestId,conversation).stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private static String safeUnit(String unit) {
        if (unit == null) return null;
        return java.util.Set.of("EGP", "count", "percent", "units", "years").contains(unit) ? unit : "recorded unit";
    }

    private Answer local(String explanation) {
        return new Answer(new AiServiceClient.AiExplanationResponse(explanation, false, "local"), List.of(), null, null);
    }

    private static String provenance(AssistantQueries.Context context, String language) {
        boolean arabic = language.equals("ar");
        return (arabic ? "**المصدر:** " : "**Source:** ") + context.source() + "\n"
                + (arabic ? "**النطاق:** " : "**Scope:** ") + context.scope() + "\n"
                + (arabic ? "**الفترة:** " : "**Period:** ") + context.from() + " – " + context.to() + "\n\n" + context.limitation();
    }

    private void markAccess(UUID conversation, UUID owner, UUID requestId, boolean enterprise, boolean manager, boolean credit) {
        if (!enterprise && !manager && !credit) return;
        transactions.executeWithoutResult(status -> {
            lockOwner(owner);
            owned(conversation, owner);
            var roles = liveRoles(owner);
            if (manager && !AssistantAccessPolicy.global(roles)
                    || enterprise && !roles.contains("MANAGER") && !roles.contains("SUPER_ADMIN")
                    || credit && !roles.contains("FINANCE") && !roles.contains("SUPER_ADMIN")) {
                throw new NotFoundException("Conversation not found");
            }
            if (manager) jdbc.update("UPDATE assistant_conversations SET manager_required=true WHERE id=?", conversation);
            if (enterprise || credit) jdbc.update("""
                    UPDATE assistant_messages SET metrics=metrics || jsonb_build_object('scope','enterprise','financeRequired',CAST(? AS boolean))
                    WHERE id=(SELECT user_message_id FROM assistant_requests WHERE conversation_id=? AND request_id=?)
                    """, credit, conversation, requestId);
        });
    }

    private record Answer(AiServiceClient.AiExplanationResponse reply, List<Metric> metrics, AssistantAnalysis analysis, String followUp) {}
    private record StoredFacts(List<Metric> metrics, AssistantAnalysis analysis, String followUp) {}


    private static String titleFor(String question) {
        String flat = question.strip().replaceAll("\\s+", " ");
        int length = flat.codePointCount(0,flat.length());
        return length <= 72 ? flat : flat.substring(0,flat.offsetByCodePoints(0,69)).stripTrailing() + "…";
    }

    private static final String SCOPE_STAMP = """
            jsonb_build_object(
              'roles', COALESCE((SELECT jsonb_agg(r.name ORDER BY r.name)
                FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=OWNER_ID),'[]'::jsonb),
              'assignments', COALESCE((SELECT jsonb_agg(a.id::text ORDER BY a.id::text)
                FROM warehouse_assignments a JOIN warehouses w ON w.id=a.warehouse_id
                WHERE a.user_id=OWNER_ID AND a.ends_at IS NULL AND a.starts_at<=clock_timestamp()
                  AND w.active AND w.operational_active
                  AND EXISTS (SELECT 1 FROM current_warehouse_assignments c WHERE c.user_id=a.user_id
                        AND c.warehouse_id=a.warehouse_id AND c.kind=a.kind)),'[]'::jsonb))
            """;

    private com.fasterxml.jackson.databind.JsonNode scopeStamp(UUID owner) {
        try {
            return json.readTree(jdbc.queryForObject("SELECT "+SCOPE_STAMP.replace("OWNER_ID","u.id")
                    +" FROM users u WHERE u.id=? AND u.is_active",String.class,owner));
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("Could not capture authorization scope",failure);
        }
    }

    private static final String VISIBLE = """
            EXISTS (SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles role ON role.id=ur.role_id
                    WHERE u.id=assistant_conversations.owner_id AND u.is_active
                    AND (role.name='MANAGER' OR role.name='SUPER_ADMIN'
                         OR (role.name='ADMIN' AND NOT manager_required AND NOT EXISTS (
                             SELECT 1 FROM assistant_messages message WHERE message.conversation_id=assistant_conversations.id
                             AND (message.metrics @> '{"scope":"enterprise"}'::jsonb
                                  OR message.metrics @> '[{"name":"Current issued receivables"}]'::jsonb)))
                         OR (role.name IN ('WAREHOUSE','PURCHASING','FINANCE') AND NOT EXISTS (
                             SELECT 1 FROM assistant_messages message WHERE message.conversation_id=assistant_conversations.id
                             AND message.speaker='user' AND NOT COALESCE(jsonb_typeof(message.metrics)='object' AND jsonb_exists(message.metrics,'accessScope'),false)))))
            AND (NOT EXISTS (SELECT 1 FROM assistant_messages m WHERE m.conversation_id=assistant_conversations.id
                              AND m.metrics @> '{"financeRequired":true}'::jsonb)
                 OR EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id
                            WHERE ur.user_id=assistant_conversations.owner_id AND r.name IN ('FINANCE','SUPER_ADMIN')))
            AND NOT EXISTS (SELECT 1 FROM assistant_messages m WHERE m.conversation_id=assistant_conversations.id
                AND m.speaker='user' AND jsonb_typeof(m.metrics)='object' AND jsonb_exists(m.metrics,'accessScope')
                AND m.metrics->'accessScope' <> (""" + SCOPE_STAMP.replace("OWNER_ID","assistant_conversations.owner_id") + """
            ))
            """;

    private List<String> liveRoles(UUID owner) {
        return jdbc.queryForList("""
                SELECT r.name FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
                WHERE u.id=? AND u.is_active
                """, String.class, owner);
    }


    private Conversation owned(UUID id, UUID owner) {
        return jdbc.query("SELECT * FROM assistant_conversations WHERE id=? AND owner_id=? AND " + VISIBLE, CONVERSATION, id, owner)
                .stream().findFirst().orElseThrow(() -> new NotFoundException("Conversation not found"));
    }

    private UUID owner() { return user.currentUserId().orElseThrow(); }

    private void lockOwner(UUID owner) {
        jdbc.query("SELECT pg_advisory_xact_lock(48924,hashtext(?))", rs -> { }, owner.toString());
    }

    private long insert(UUID id, String speaker, String body, boolean simulated, String source, Object metrics) {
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
        try {
            if (value == null) return List.of();
            var node = json.readTree(value);
            if (node.isObject()) node = node.path("metrics");
            return node.isArray() ? json.convertValue(node, new TypeReference<>() {}) : List.of();
        }
        catch (JsonProcessingException cause) { throw new IllegalStateException("Could not read assistant metrics", cause); }
    }

    private AssistantAnalysis readAnalysis(String value) {
        try {
            if (value == null) return null;
            var analysis = json.readTree(value).path("analysis");
            return analysis.isObject() ? json.treeToValue(analysis, AssistantAnalysis.class) : null;
        } catch (JsonProcessingException cause) { throw new IllegalStateException("Could not read assistant analysis", cause); }
    }

    public record Metric(String name, Number value, String unit) {}
    public record Conversation(UUID id, String title, Instant updatedAt) {}
    public record Message(long id, String speaker, String body, boolean simulated, List<Metric> metrics,
                          Instant createdAt, UUID requestId, String requestState, String responseSource, AssistantAnalysis analysis) {}
    public record History(Conversation conversation, List<Message> messages) {}
    public record SendResult(History history, String error) {}
}
