package com.distribumind.modules.assistant;

import org.junit.jupiter.api.extension.RegisterExtension;
import com.distribumind.shared.integration.DisposablePostgres;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;

import com.distribumind.modules.analytics.application.service.DashboardService;
import com.distribumind.modules.analytics.application.service.WorkspaceAnalytics;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.planning.application.service.PlanningService;
import com.distribumind.modules.planning.application.service.ScenarioCalculator;
import com.distribumind.modules.planning.application.service.ScenarioService;
import com.distribumind.modules.planning.infrastructure.persistence.repository.ScenarioResultRepository;
import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.shared.integration.AiServiceClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({com.distribumind.modules.warehouses.application.service.WarehouseAccess.class,
        AssistantService.class, AssistantQueries.class, AssistantRecords.class, DashboardService.class, WorkspaceAnalytics.class, ObjectMapper.class,
        PlanningService.class, ScenarioService.class, ScenarioResultRepository.class, AssistantQuota.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AssistantPostgresIntegrationTest {
    @RegisterExtension static final DisposablePostgres postgres = new DisposablePostgres("postgres:16-alpine");
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }
    @MockitoBean CurrentUserFacade user;
    @MockitoBean AiServiceClient ai;
    @MockitoBean com.distribumind.modules.analytics.application.service.BusinessIntelligence intelligence;
    @MockitoBean com.distribumind.modules.finance.application.service.FinancialModels financialModels;
    @MockitoBean com.distribumind.modules.optimization.OptimizationService optimization;
    @MockitoBean AssistantDecisionSupport decisions;
    @MockitoBean com.distribumind.modules.analytics.application.service.ProfitabilityService profitability;
    @MockitoBean com.distribumind.modules.sales.presentation.controller.SalesOrderController sales;
    @MockitoBean com.distribumind.modules.finance.presentation.controller.BillingController billing;
    @MockitoBean com.distribumind.modules.procurement.presentation.controller.PurchaseOrderController purchases;
    @MockitoBean com.distribumind.modules.delivery.presentation.controller.DeliveryPlanController deliveries;
    @MockitoBean ScenarioCalculator calculator;
    @MockitoBean com.distribumind.modules.planning.application.service.BusinessSimulation simulation;
    @Autowired JdbcTemplate jdbc;
    @Autowired AssistantService assistant;
    @Autowired WorkspaceAnalytics analytics;

    @Test
    void persistsSimulatedResponsesAndProtectsConversationOwnership() {
        UUID first = account("first"), second = account("second");
        when(user.currentUserId()).thenReturn(Optional.of(first));
        when(ai.assistant(any())).thenReturn(Optional.of(new AiServiceClient.AiExplanationResponse("Verified metrics", true)));
        UUID id = assistant.create().id();
        var sent = send(id, "Review stock");
        assertNull(sent.error());
        assertEquals("Review stock", sent.history().conversation().title());
        assertTrue(sent.history().messages().get(1).simulated());
        assertFalse(sent.history().messages().get(1).metrics().isEmpty());
        when(user.currentUserId()).thenReturn(Optional.of(second));
        assertTrue(assistant.list().isEmpty());
        assertThrows(NotFoundException.class, () -> assistant.history(id));
        assertThrows(NotFoundException.class, () -> assistant.rename(id,"Cross-owner edit"));
        assertThrows(NotFoundException.class, () -> send(id,"Cross-owner message"));
        assertThrows(NotFoundException.class, () -> assistant.delete(id));
    }

    @Test
    void aggregatesIssuedSalesWithoutCountingDrafts() {
        UUID customer = jdbc.queryForObject("INSERT INTO customers(name,code) VALUES ('Test','T1') RETURNING id", UUID.class);
        LocalDate day = LocalDate.of(2026,12,7);
        jdbc.update("""
                INSERT INTO invoices(invoice_number,customer_id,issue_date,due_date,status,total_amount)
                VALUES ('A',?,?,?,'UNPAID',25),('B',?,?,?,'DRAFT',90)
                """, customer,day,day,customer,day,day);
        var report=analytics.report(day,day);
        assertEquals(1,report.trend().size());
        assertEquals(0,new BigDecimal("25").compareTo((BigDecimal) report.trend().get(0).get("revenue")));
        assertEquals(0,new BigDecimal("25").compareTo((BigDecimal) report.current().get("receivables")));
        assertTrue(analytics.report(day.minusDays(1),day.minusDays(1)).trend().isEmpty());
    }

    @Test
    void usesManagerPlanningContextAndOnlyTheCurrentUsersScenario() {
        UUID first = account("scenario-owner"), peer = account("scenario-peer");
        var authentication = new UsernamePasswordAuthenticationToken("fixture", null,
                List.of(new SimpleGrantedAuthority("ROLE_MANAGER")));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        when(ai.assistant(any())).thenReturn(Optional.of(new AiServiceClient.AiExplanationResponse("Verified metrics", true)));
        try {
            UUID scenario = jdbc.queryForObject("""
                    INSERT INTO scenarios(name,scenario_type,baseline_period,inputs_json,created_by,formula_version,status)
                    VALUES ('Fixture','ADD_VEHICLES','2026-01-01/2026-01-31','{}',?,'1.0.0','RUN') RETURNING id
                    """, UUID.class, first);
            jdbc.update("""
                    INSERT INTO scenario_results(scenario_id,metric_name,baseline_value,scenario_value,unit)
                    VALUES (?,'Registered load capacity',100,150,'kg')
                    """, scenario);
            when(user.currentUserId()).thenReturn(Optional.of(first));
            UUID chat = assistant.create().id();
            var results = send(chat, "Explain my scenario").history().messages().get(1).metrics();
            assertEquals(2, results.size());
            assertEquals(0, BigDecimal.valueOf(150).compareTo(new BigDecimal(results.get(1).value().toString())));
            var demand = send(chat, "Summarize demand planning").history().messages().get(3).metrics();
            assertEquals(2, demand.size());

            when(user.currentUserId()).thenReturn(Optional.of(peer));
            var peerResults = send(assistant.create().id(), "Explain a scenario").history().messages().get(1).metrics();
            assertTrue(peerResults.isEmpty());
            verify(ai, times(2)).assistant(any());

            when(user.currentUserId()).thenReturn(Optional.of(first));
            jdbc.update("DELETE FROM user_roles WHERE user_id=?", first);
            jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE name='ADMIN'", first);
            assertThrows(NotFoundException.class, () -> assistant.history(chat));
            assertThrows(NotFoundException.class, () -> send(chat, "Retry restricted context"));
            assertTrue(assistant.list().stream().noneMatch(row -> row.id().equals(chat)));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void retriesSavedMessageWithoutDuplicatingItAndReturnsTheCompletedRequestOnReplay() {
        UUID owner = account("retry-owner");
        when(user.currentUserId()).thenReturn(Optional.of(owner));
        when(ai.assistant(any())).thenReturn(Optional.empty(), reply());
        UUID chat = assistant.create().id(), request = UUID.randomUUID();
        assertEquals("FAILED", assistant.send(chat, request, "Review stock").history().messages().get(0).requestState());
        assertEquals(2, assistant.retry(chat, request).history().messages().size());
        assertEquals(2, assistant.send(chat, request, "Review stock").history().messages().size());
        assertEquals(2, assistant.retry(chat, request).history().messages().size());
        verify(ai, times(2)).assistant(any());
    }

    @Test
    void quotaSurvivesChatDeletionAndExpiresForTheOriginalUserOnly() {
        UUID owner = account("quota-owner"), peer = account("quota-peer");
        when(user.currentUserId()).thenReturn(Optional.of(owner));
        when(ai.assistant(any())).thenReturn(reply());
        for (int index = 0; index < 6; index++) {
            UUID chat = assistant.create().id();
            send(chat, "Review stock");
            assistant.delete(chat);
        }
        UUID chat = assistant.create().id();
        var failure = assertThrows(AssistantQuota.RateLimited.class, () -> send(chat, "Review stock"));
        assertNotNull(failure.getHeaders().getFirst("Retry-After"));
        assertTrue(assistant.history(chat).messages().isEmpty());
        when(user.currentUserId()).thenReturn(Optional.of(peer));
        assertEquals(2, send(assistant.create().id(), "Review stock").history().messages().size());
        jdbc.update("UPDATE assistant_usage_events SET started_at=now()-interval '2 minutes' WHERE user_id=?", owner);
        when(user.currentUserId()).thenReturn(Optional.of(owner));
        assertEquals(2, send(chat, "Review stock").history().messages().size());
    }

    @Test
    void slowProviderHoldsNoTransactionAndDoesNotBlockTheSameOwnersOtherOperations() throws Exception {
        UUID owner = account("slow-owner");
        when(user.currentUserId()).thenReturn(Optional.of(owner));
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(ai.assistant(any())).thenAnswer(invocation -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            entered.countDown();
            assertTrue(release.await(15, TimeUnit.SECONDS));
            return reply();
        });
        UUID chat = assistant.create().id(), request = UUID.randomUUID();
        var workers = Executors.newFixedThreadPool(2);
        try {
            var active = workers.submit(() -> assistant.send(chat, request, "Review stock"));
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            var duplicate = workers.submit(() -> assistant.retry(chat, request)).get(5, TimeUnit.SECONDS);
            assertEquals("PROCESSING", duplicate.history().messages().get(0).requestState());
            workers.submit(() -> assistant.rename(chat, "Updated while provider waits")).get(5, TimeUnit.SECONDS);
            workers.submit(() -> assistant.delete(chat)).get(5, TimeUnit.SECONDS);
            assertNotNull(jdbc.queryForObject("SELECT count(*) FROM products", Integer.class));
            release.countDown();
            assertInstanceOf(NotFoundException.class,
                    assertThrows(java.util.concurrent.ExecutionException.class, () -> active.get(5, TimeUnit.SECONDS)).getCause());
            verify(ai).assistant(any());
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM assistant_usage_events WHERE user_id=?", Integer.class, owner));
        } finally {
            release.countDown();
            workers.shutdownNow();
        }
    }

    @Test
    void interruptedRequestCanBeRetriedAfterLeaseExpiry() {
        UUID owner = account("stale-owner");
        when(user.currentUserId()).thenReturn(Optional.of(owner));
        when(ai.assistant(any())).thenReturn(Optional.empty(), reply());
        UUID chat = assistant.create().id(), request = UUID.randomUUID();
        assistant.send(chat, request, "Review stock");
        jdbc.update("""
                UPDATE assistant_requests SET state='PROCESSING',lease_until=now()-interval '1 second'
                WHERE conversation_id=? AND request_id=?
                """, chat, request);
        assertEquals("FAILED", assistant.history(chat).messages().get(0).requestState());
        assertEquals(2, assistant.retry(chat, request).history().messages().size());
        assertEquals(2, jdbc.queryForObject("SELECT attempt FROM assistant_requests WHERE request_id=?", Integer.class, request));
    }

    @Test
    void simultaneousSendsInSeparateChatsShareTheLastQuotaSlot() throws Exception {
        UUID owner = account("concurrent-quota");
        when(user.currentUserId()).thenReturn(Optional.of(owner));
        when(ai.assistant(any())).thenReturn(reply());
        UUID first = assistant.create().id(), second = assistant.create().id();
        for (int index = 0; index < 5; index++) send(first, "Review stock");
        var workers = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            var requests = List.of(first, second).stream().map(chat -> workers.submit(() -> {
                assertTrue(start.await(5, TimeUnit.SECONDS));
                try {
                    send(chat, "Review stock");
                    return true;
                } catch (AssistantQuota.RateLimited expected) {
                    return false;
                }
            })).toList();
            start.countDown();
            assertNotEquals(requests.get(0).get(10, TimeUnit.SECONDS),requests.get(1).get(10, TimeUnit.SECONDS));
            verify(ai,times(6)).assistant(any());
        } finally {
            workers.shutdownNow();
        }
    }

    private AssistantService.SendResult send(UUID chat, String question) {
        return assistant.send(chat, UUID.randomUUID(), question);
    }

    private Optional<AiServiceClient.AiExplanationResponse> reply() {
        return Optional.of(new AiServiceClient.AiExplanationResponse("Verified metrics", true));
    }

    private UUID account(String name) {
        UUID id = jdbc.queryForObject("INSERT INTO users(full_name,email,password_hash) VALUES (?,?,?) RETURNING id",
                UUID.class, name, name+"@example.test", "fixture");
        jdbc.update("INSERT INTO user_roles SELECT ?,id FROM roles WHERE name=?",id,name.startsWith("scenario") ? "MANAGER" : "ADMIN");
        return id;
    }
}
