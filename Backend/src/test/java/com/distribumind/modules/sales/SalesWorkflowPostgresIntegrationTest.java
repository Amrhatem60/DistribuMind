package com.distribumind.modules.sales;

import org.junit.jupiter.api.extension.RegisterExtension;
import com.distribumind.shared.integration.DisposablePostgres;

import com.distribumind.shared.integration.WarehouseFixture;

import static com.distribumind.modules.pricing.presentation.dto.PriceListDtos.*;
import static com.distribumind.modules.finance.presentation.dto.BillingDtos.*;
import static com.distribumind.modules.sales.presentation.dto.FulfilmentDtos.*;
import static com.distribumind.modules.sales.presentation.dto.SalesOrderDtos.*;
import static org.junit.jupiter.api.Assertions.*;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.analytics.application.service.ProfitabilityService;
import com.distribumind.modules.auth.application.service.CurrentUserService;
import com.distribumind.modules.auth.infrastructure.persistence.repository.DeliveryDriverDirectory;
import com.distribumind.modules.catalog.application.service.CatalogService;
import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.delivery.application.service.DeliveryPlanService;
import com.distribumind.modules.delivery.infrastructure.persistence.DeliveryPlanRepository;
import com.distribumind.modules.delivery.presentation.dto.DeliveryPlanDtos.PlanRequest;
import com.distribumind.modules.delivery.presentation.dto.DeliveryPlanDtos.StopResult;
import com.distribumind.modules.delivery.presentation.dto.DeliveryPlanDtos.StopUpdate;
import com.distribumind.modules.finance.application.service.CreditExposureService;
import com.distribumind.modules.finance.application.service.BillingService;
import com.distribumind.modules.finance.application.service.InvoiceIssuerBrand;
import com.distribumind.modules.finance.infrastructure.persistence.BillingRepository;
import com.distribumind.modules.finance.infrastructure.persistence.ReceivablesRepository;
import com.distribumind.modules.inventory.application.service.InventoryService;
import com.distribumind.modules.pricing.application.service.PricingService;
import com.distribumind.modules.pricing.infrastructure.persistence.PriceListRepository;
import com.distribumind.modules.planning.application.service.ScenarioCalculator;
import com.distribumind.modules.planning.application.service.PlanningService;
import com.distribumind.modules.planning.application.service.ScenarioService;
import com.distribumind.modules.planning.infrastructure.persistence.repository.ScenarioResultRepository;
import com.distribumind.modules.planning.presentation.dto.ScenarioDtos.ScenarioRequest;
import com.distribumind.modules.planning.presentation.dto.PlanningDtos.ReorderLevelRequest;
import com.distribumind.modules.returns.application.service.ReturnService;
import com.distribumind.modules.returns.infrastructure.persistence.ReturnRepository;
import com.distribumind.modules.returns.presentation.dto.ReturnDtos.Disposition;
import com.distribumind.modules.returns.presentation.dto.ReturnDtos.Inspection;
import com.distribumind.modules.returns.presentation.dto.ReturnDtos.InspectionLine;
import com.distribumind.modules.returns.presentation.dto.ReturnDtos.Request;
import com.distribumind.modules.returns.presentation.dto.ReturnDtos.RequestLine;
import com.distribumind.modules.sales.application.service.FulfilmentService;
import com.distribumind.modules.sales.application.service.SalesOrderReservationService;
import com.distribumind.modules.sales.application.service.SalesOrderService;
import com.distribumind.modules.sales.infrastructure.persistence.FulfilmentRepository;
import com.distribumind.modules.sales.infrastructure.persistence.SalesCommitmentRepository;
import com.distribumind.modules.sales.infrastructure.persistence.SalesBillingRepository;
import com.distribumind.modules.sales.infrastructure.persistence.SalesOrderRepository;
import com.distribumind.modules.warehouses.application.service.WarehouseService;
import com.distribumind.shared.document.DocumentNumberService;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.integration.AiServiceClient;
import com.distribumind.shared.settings.SystemSettingsService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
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

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({com.distribumind.modules.warehouses.application.service.WarehouseAccess.class,
        com.distribumind.shared.approval.IndependentApproval.class,
        com.fasterxml.jackson.databind.ObjectMapper.class,
        SalesOrderService.class, SalesOrderRepository.class, SalesOrderReservationService.class,
        com.distribumind.modules.sales.infrastructure.persistence.SalesCommercialRepository.class,
        com.distribumind.modules.sales.infrastructure.persistence.ShipmentRepository.class,
        com.distribumind.modules.sales.application.service.ShipmentService.class,
        FulfilmentService.class, FulfilmentRepository.class, PricingService.class, PriceListRepository.class,
        CreditExposureService.class, SalesCommitmentRepository.class, ReceivablesRepository.class,
        BillingService.class, InvoiceIssuerBrand.class, BillingRepository.class, SalesBillingRepository.class,
        com.distribumind.modules.finance.infrastructure.persistence.SettlementRepository.class,
        InventoryService.class, com.distribumind.modules.inventory.application.service.InventoryPosting.class, WarehouseService.class, CatalogService.class, CustomerService.class,
        CurrentUserService.class, AuditService.class, DocumentNumberService.class, SystemSettingsService.class,
        DeliveryDriverDirectory.class, DeliveryPlanService.class, DeliveryPlanRepository.class, ProfitabilityService.class,
        ReturnService.class, ReturnRepository.class, ScenarioCalculator.class, ScenarioService.class,
        ScenarioResultRepository.class, PlanningService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SalesWorkflowPostgresIntegrationTest {
    @RegisterExtension
    static final DisposablePostgres postgres = new DisposablePostgres("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired PricingService pricing;
    @Autowired SalesOrderService orders;
    @Autowired FulfilmentService fulfilments;
    @Autowired com.distribumind.modules.sales.application.service.ShipmentService shipments;
    @Autowired InventoryService inventory;
    @Autowired BillingService billing;
    @Autowired CreditExposureService credit;
    @Autowired DeliveryPlanService delivery;
    @Autowired ProfitabilityService profitability;
    @Autowired ReturnService returns;
    @Autowired ScenarioService scenarios;
    @Autowired ScenarioCalculator calculator;
    @Autowired PlanningService planning;
    @MockitoBean AiServiceClient ai;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void confirmationRequiresDurableReservationEvenWhenAvailabilityIsSufficient() {
        var fixture = commitmentFixture("OFF", "100.00");
        var order = draft(fixture, "80");
        jdbc.update("UPDATE system_settings SET value='false' WHERE key='reservation_enabled'");
        try {
            assertThrows(ConflictException.class, () -> orders.confirm(order.order().id(), new Confirmation(null, null), true));
            assertEquals("DRAFT", orders.get(order.order().id(), false).order().status());
            assertEquals(0, inventory.balances(fixture.product(), fixture.warehouse()).get(0).reservedQuantity().signum());
        } finally {
            jdbc.update("UPDATE system_settings SET value='true' WHERE key='reservation_enabled'");
        }
    }

    @Test
    void concurrentConfirmationsRespectStockAndCustomerCreditCaps() throws Exception {
        var stock = commitmentFixture("STOCK", "1000.00");
        assertEquals(1, raceConfirms(stock, draft(stock, "80"), draft(stock, "80")));
        assertEquals(new BigDecimal("80.000"), inventory.balances(stock.product(), stock.warehouse()).get(0).reservedQuantity());

        var creditCap = commitmentFixture("CREDIT", "100.00");
        assertEquals(1, raceConfirms(creditCap, draft(creditCap, "60"), draft(creditCap, "60")));
        assertEquals(new BigDecimal("60.00"), credit.get(creditCap.customer(), false).exposure());
    }

    @Test
    void creditExceptionBindsAmountRevisionReviewerExpiryAndConfirmationReplay() {
        var fixture = commitmentFixture("EXCEPTION", "100000.00", "1000.00");
        jdbc.update("""
                INSERT INTO invoices(invoice_number,customer_id,issue_date,due_date,total_amount,status)
                VALUES ('C1-OLD-AR',?,CURRENT_DATE,CURRENT_DATE,80000,'UNPAID')
                """, fixture.customer());
        var draft = draft(fixture, "30");
        UUID order = draft.order().id();
        assertThrows(ConflictException.class, () -> orders.confirm(order, new Confirmation(null, null), true));
        var first = orders.requestCreditException(order, "Documented test exception", true);
        assertEquals(new BigDecimal("110000.00"), first.projectedExposure());
        assertEquals(new BigDecimal("10000.00"), first.excess());
        assertThrows(com.distribumind.shared.exception.NotFoundException.class, () -> orders.approveCreditException(order, first.id()));
        UUID requester = jdbc.queryForObject("SELECT id FROM users WHERE email=?", UUID.class, fixture.email());
        WarehouseFixture.grant(jdbc, requester, "FINANCE");
        WarehouseFixture.login(fixture.email(), "MANAGER", "FINANCE");
        assertThrows(ConflictException.class, () -> orders.approveCreditException(order, first.id()));
        WarehouseFixture.account(jdbc, "c1-review@workflow.test", "FINANCE");
        WarehouseFixture.login("c1-review@workflow.test", "FINANCE");
        orders.approveCreditException(order, first.id());
        WarehouseFixture.login(fixture.email(), "MANAGER");
        jdbc.update("UPDATE sales_credit_exception_requests SET expires_at=clock_timestamp() WHERE id=?", first.id());
        assertThrows(ConflictException.class, () -> orders.confirm(order,
                new Confirmation(null, null, null, first.id(), UUID.randomUUID(), draft.order().version()), true));

        var previousRevision = orders.requestCreditException(order, "Prior revision test exception", true);
        WarehouseFixture.login("c1-review@workflow.test", "FINANCE");
        orders.approveCreditException(order, previousRevision.id());
        WarehouseFixture.login(fixture.email(), "MANAGER");
        var revised = orders.saveDraft(order, new DraftRequest(fixture.customer(), fixture.warehouse(),
                draft.order().orderDate(), draft.order().requiredDate(), PaymentType.CREDIT,
                List.of(new LineRequest(fixture.product(), new BigDecimal("30"), BigDecimal.ZERO))), false);
        assertThrows(ConflictException.class, () -> orders.confirm(order,
                new Confirmation(null, null, null, previousRevision.id(), UUID.randomUUID(), revised.order().version()), true));
        var approved = orders.requestCreditException(order, "Reissued test exception", true);
        WarehouseFixture.login("c1-review@workflow.test", "FINANCE");
        orders.approveCreditException(order, approved.id());
        WarehouseFixture.login(fixture.email(), "MANAGER");
        jdbc.update("UPDATE invoices SET total_amount=81000 WHERE invoice_number='C1-OLD-AR'");
        UUID key = UUID.randomUUID();
        var command = new Confirmation(null, null, null, approved.id(), key, revised.order().version());
        assertThrows(ConflictException.class, () -> orders.confirm(order, command, true));
        jdbc.update("UPDATE invoices SET total_amount=80000 WHERE invoice_number='C1-OLD-AR'");
        assertEquals("CONFIRMED", orders.confirm(order, command, true).order().status());
        assertEquals(order, orders.confirm(order, command, true).order().id());
        assertThrows(ConflictException.class, () -> orders.confirm(order,
                new Confirmation(null, null, null, null, key, revised.order().version()), true));
        assertEquals(new BigDecimal("110000.00"), credit.get(fixture.customer(), false).exposure());
    }

    @Test
    void prepaidFundsCannotSupportTwoOrdersAndCancellationReleasesOnlyTheCommitment() {
        var fixture = commitmentFixture("PREPAID", "0.00");
        UUID actor = jdbc.queryForObject("SELECT id FROM users WHERE email=?", UUID.class, fixture.email());
        String[] roles = {"MANAGER", "WAREHOUSE", "FINANCE", "DELIVERY_COORDINATOR", "DELIVERY"};
        WarehouseFixture.grant(jdbc, actor, roles);
        WarehouseFixture.login(fixture.email(), roles);
        UUID payment = billing.recordPayment(UUID.randomUUID(), new PaymentRequest(fixture.customer(), LocalDate.now(),
                new BigDecimal("60.00"), PaymentMethod.TRANSFER, "Prepaid test funds", List.of())).id();
        var first = draft(fixture, "60", PaymentType.CASH);
        var second = draft(fixture, "60", PaymentType.CASH);
        assertThrows(ConflictException.class, () -> orders.confirm(first.order().id(), new Confirmation(null, null), true));
        orders.confirm(first.order().id(), new Confirmation(null, null, payment, null, UUID.randomUUID(), 0L), true);
        assertEquals(new BigDecimal("0.00"), credit.get(fixture.customer(), false).exposure());
        assertThrows(ConflictException.class, () -> orders.confirm(second.order().id(),
                new Confirmation(null, null, payment, null, UUID.randomUUID(), 0L), true));
        orders.cancel(first.order().id(), "Test cancellation", false);
        orders.confirm(second.order().id(), new Confirmation(null, null, payment, null, UUID.randomUUID(), 0L), true);
        var balance = inventory.balances(fixture.product(), fixture.warehouse()).get(0);
        assertEquals(new BigDecimal("100.000"), balance.quantity());
        assertEquals(new BigDecimal("60.000"), balance.reservedQuantity());
        jdbc.update("UPDATE customers SET address='Prepaid delivery' WHERE id=?", fixture.customer());
        jdbc.update("UPDATE products SET weight=1,volume=0.01,dispatch_dimensions_verified=true WHERE id=?", fixture.product());
        UUID shipment = UUID.randomUUID();
        UUID order = second.order().id();
        shipments.pick(order, shipment, new com.distribumind.modules.sales.presentation.dto.ShipmentDtos.PickRequest(
                List.of(new IssueLine(second.items().get(0).id(), new BigDecimal("50"))), "Agreed prepaid split", 1L));
        shipments.pack(order, shipment);
        UUID vehicle = jdbc.queryForObject("""
                INSERT INTO vehicles(registration_number,capacity,capacity_unit,volume_capacity_m3)
                VALUES ('C1-PREPAID-VEHICLE',50,'kg',0.5) RETURNING id
                """, UUID.class);
        var plan = delivery.create(new PlanRequest(LocalDate.now(), vehicle, actor, List.of(shipment)));
        delivery.assign(plan.id());
        delivery.dispatch(plan.id());
        delivery.finishStop(plan.id(), plan.stops().get(0).id(), new StopUpdate(StopResult.DELIVERED, "Prepaid proof"));
        UUID invoice = billing.createInvoice(new InvoiceRequest(order, List.of(shipment))).invoice().id();
        assertEquals("PAID", billing.issue(invoice).invoice().status());
        assertEquals(new BigDecimal("10.00"), billing.payment(payment).unallocated());
        assertEquals(new BigDecimal("0.00"), billing.payment(payment).available());
        assertEquals(new BigDecimal("0.00"), credit.get(fixture.customer(), false).exposure());
    }

    private long raceConfirms(CommitmentFixture fixture, OrderDetail first, OrderDetail second) throws Exception {
        var ready = new CyclicBarrier(2);
        var workers = Executors.newFixedThreadPool(2);
        try {
            var attempts = List.of(first, second).stream().map(order -> workers.submit(() -> {
                WarehouseFixture.login(fixture.email(), "MANAGER");
                try {
                    ready.await(10, TimeUnit.SECONDS);
                    orders.confirm(order.order().id(), new Confirmation(null, null), true);
                    return true;
                } catch (ConflictException expected) {
                    return false;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            })).toList();
            long successes = 0;
            for (var attempt : attempts) {
                if (attempt.get(20, TimeUnit.SECONDS)) successes++;
            }
            return successes;
        } finally {
            workers.shutdownNow();
        }
    }

    private OrderDetail draft(CommitmentFixture fixture, String quantity) {
        return draft(fixture, quantity, PaymentType.CREDIT);
    }

    private OrderDetail draft(CommitmentFixture fixture, String quantity, PaymentType paymentType) {
        return orders.saveDraft(null, new DraftRequest(fixture.customer(), fixture.warehouse(), LocalDate.now(), null,
                paymentType, List.of(new LineRequest(fixture.product(), new BigDecimal(quantity), BigDecimal.ZERO))), false);
    }

    private CommitmentFixture commitmentFixture(String code, String limit) {
        return commitmentFixture(code, limit, "1.00");
    }

    private CommitmentFixture commitmentFixture(String code, String limit, String price) {
        String email = "c1-" + code.toLowerCase(java.util.Locale.ROOT) + "@workflow.test";
        UUID actor = WarehouseFixture.account(jdbc, email, "MANAGER", "WAREHOUSE");
        WarehouseFixture.login(email, "MANAGER");
        UUID customer = jdbc.queryForObject("""
                INSERT INTO customers(code,name,credit_limit,sales_rep_id) VALUES (?, 'C1 fixture',?,?) RETURNING id
                """, UUID.class, code, new BigDecimal(limit), actor);
        UUID warehouse = jdbc.queryForObject("""
                INSERT INTO warehouses(id,code,name,address,created_at,updated_at)
                VALUES (gen_random_uuid(),?, 'C1 fixture', 'Test address',now(),now()) RETURNING id
                """, UUID.class, code);
        WarehouseFixture.term(jdbc, warehouse, actor, true);
        UUID unit = jdbc.queryForObject("INSERT INTO units(code,name) VALUES (?,'Each') RETURNING id", UUID.class, code);
        UUID category = jdbc.queryForObject("INSERT INTO categories(name) VALUES (?) RETURNING id", UUID.class, code);
        UUID product = jdbc.queryForObject("""
                INSERT INTO products(sku,name,unit_id,category_id) VALUES (?, 'C1 product',?,?) RETURNING id
                """, UUID.class, code, unit, category);
        jdbc.update("""
                INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,updated_at,avg_cost,avg_cost_known,valuation_state,known_value)
                VALUES (gen_random_uuid(),?,?,100,now(),1,true,'KNOWN',100)
                """, product, warehouse);
        pricing.save(null, new ListRequest(code, null, null, null, true,
                List.of(new TierRequest(product, BigDecimal.ZERO, new BigDecimal(price)))));
        return new CommitmentFixture(customer, warehouse, product, email);
    }

    private record CommitmentFixture(UUID customer, UUID warehouse, UUID product, String email) {}

    @Test
    void settlementsLeaveUnappliedFundsAndSerializeCompetingAllocations() throws Exception {
        var fixture = commitmentFixture("SETTLE", "100000.00");
        UUID actor = jdbc.queryForObject("SELECT id FROM users WHERE email=?", UUID.class, fixture.email());
        WarehouseFixture.grant(jdbc, actor, "FINANCE");
        WarehouseFixture.login(fixture.email(), "FINANCE");
        UUID first = historicalInvoice(fixture.customer(), "SETTLE-1", "10000.00");
        UUID second = historicalInvoice(fixture.customer(), "SETTLE-2", "3000.00");
        UUID third = historicalInvoice(fixture.customer(), "SETTLE-3", "3000.00");
        UUID paymentId = UUID.randomUUID();
        var request = new PaymentRequest(fixture.customer(), LocalDate.now(), new BigDecimal("12000.00"), PaymentMethod.TRANSFER,
                "Verified test receipt", List.of(new Allocation(first, new BigDecimal("10000.00"))));
        var payment = billing.recordPayment(paymentId, request);
        assertEquals(new BigDecimal("2000.00"), payment.unallocated());
        assertEquals(new BigDecimal("0.00"), billing.invoice(first, false).invoice().outstanding());
        var ready = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        Settlement posted;
        try {
            var attempts = List.of(second, third).stream().map(invoice -> pool.submit(() -> {
                WarehouseFixture.login(fixture.email(), "FINANCE");
                try {
                    ready.await(10, TimeUnit.SECONDS);
                    return billing.applyPayment(UUID.randomUUID(), paymentId, new Allocation(invoice, new BigDecimal("1500.00")));
                } catch (ConflictException expected) {
                    return null;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            })).toList();
            var accepted = new java.util.ArrayList<Settlement>();
            for (var attempt : attempts) {
                var result = attempt.get(20, TimeUnit.SECONDS);
                if (result != null) accepted.add(result);
            }
            assertEquals(1, accepted.size());
            posted = accepted.get(0);
        } finally {
            pool.shutdownNow();
        }
        assertEquals(new BigDecimal("500.00"), billing.recordPayment(paymentId, request).unallocated());
        assertEquals(posted, billing.applyPayment(posted.id(), paymentId, new Allocation(posted.invoiceId(), posted.amount())));
        UUID correction = UUID.randomUUID();
        billing.requestCorrection(correction, posted.invoiceId(), new CorrectionRequest(posted.id(), "Wrong invoice"));
        assertThrows(ConflictException.class, () -> billing.approveCorrection(posted.invoiceId(), correction));
        WarehouseFixture.account(jdbc, "c3-second-finance@workflow.test", "FINANCE");
        WarehouseFixture.login("c3-second-finance@workflow.test", "FINANCE");
        assertTrue(billing.approveCorrection(posted.invoiceId(), correction).applied());
        assertEquals(new BigDecimal("2000.00"), billing.payment(paymentId).unallocated());
        assertEquals(new BigDecimal("3000.00"), billing.invoice(posted.invoiceId(), false).invoice().outstanding());
    }

    private UUID historicalInvoice(UUID customer, String number, String amount) {
        return jdbc.queryForObject("""
                INSERT INTO invoices(invoice_number,customer_id,issue_date,due_date,total_amount,status)
                VALUES (?,?,CURRENT_DATE,CURRENT_DATE,?,'UNPAID') RETURNING id
                """, UUID.class, number, customer, new BigDecimal(amount));
    }

    @Test
    void originalCostAndDamagedCustodyRemainSeparateFromExcessCredit() {
        var fixture = commitmentFixture("DAMAGE", "15000.00", "150.00");
        UUID actor = jdbc.queryForObject("SELECT id FROM users WHERE email=?", UUID.class, fixture.email());
        String[] roles = {"MANAGER", "WAREHOUSE", "DELIVERY_COORDINATOR", "DELIVERY", "FINANCE"};
        WarehouseFixture.grant(jdbc, actor, roles);
        WarehouseFixture.login(fixture.email(), roles);
        jdbc.update("UPDATE customers SET address='Test delivery' WHERE id=?", fixture.customer());
        jdbc.update("UPDATE products SET weight=1,volume=0.01,dispatch_dimensions_verified=true WHERE id=?", fixture.product());
        jdbc.update("UPDATE stock_balances SET avg_cost=12,known_value=1200 WHERE product_id=?", fixture.product());
        var draft = draft(fixture, "10");
        UUID order = draft.order().id();
        orders.confirm(order, new Confirmation(null, null), true);
        UUID sellable = UUID.randomUUID();
        UUID damaged = UUID.randomUUID();
        var line = draft.items().get(0).id();
        shipments.pick(order, sellable, new com.distribumind.modules.sales.presentation.dto.ShipmentDtos.PickRequest(
                List.of(new IssueLine(line, new BigDecimal("3"))), "Split accepted", 1L));
        shipments.pack(order, sellable);
        shipments.pick(order, damaged, new com.distribumind.modules.sales.presentation.dto.ShipmentDtos.PickRequest(
                List.of(new IssueLine(line, new BigDecimal("7"))), null, 1L));
        shipments.pack(order, damaged);
        UUID vehicle = jdbc.queryForObject("""
                INSERT INTO vehicles(registration_number,capacity,capacity_unit,volume_capacity_m3)
                VALUES ('C3-RETURN-VEHICLE',10,'kg',0.1) RETURNING id
                """, UUID.class);
        var plan = delivery.create(new PlanRequest(LocalDate.now(), vehicle, actor, List.of(sellable, damaged)));
        delivery.assign(plan.id());
        delivery.dispatch(plan.id());
        for (var stop : plan.stops()) delivery.finishStop(plan.id(), stop.id(), new StopUpdate(StopResult.DELIVERED, "POD-" + stop.sequence()));
        var invoice = billing.createInvoice(new InvoiceRequest(order, List.of(sellable, damaged)));
        UUID invoiceId = invoice.invoice().id();
        billing.issue(invoiceId);
        billing.recordPayment(UUID.randomUUID(), new PaymentRequest(fixture.customer(), LocalDate.now(),
                new BigDecimal("500.00"), PaymentMethod.TRANSFER, null, List.of(new Allocation(invoiceId, new BigDecimal("500.00")))));
        assertEquals(new BigDecimal("1000.00"), billing.invoice(invoiceId, false).invoice().outstanding());
        var items = invoice.items().stream().map(item -> new RequestLine(item.fulfilmentItemId(), item.quantity())).toList();
        var returned = returns.create(new Request(invoiceId, "Original shipment return", items));
        returns.inspect(returned.id(), new Inspection(returned.items().stream().map(item ->
                item.quantity().compareTo(new BigDecimal("3")) == 0
                        ? new InspectionLine(item.id(), Disposition.RESTOCKABLE, fixture.warehouse(), "Sealed")
                        : new InspectionLine(item.id(), Disposition.DAMAGED, null, "Hold for disposition")).toList()));
        jdbc.update("UPDATE stock_balances SET avg_cost=20,known_value=1800 WHERE product_id=?", fixture.product());
        returns.receive(returned.id());
        assertEquals("RECEIVED", returns.receive(returned.id()).status());
        assertEquals(new BigDecimal("93.000"), inventory.balances(fixture.product(), fixture.warehouse()).get(0).quantity());
        assertEquals(new BigDecimal("36.000000"), jdbc.queryForObject("""
                SELECT carrying_value_delta FROM inventory_operations WHERE source_id=? AND event='RETURN_IN'
                """, BigDecimal.class, returned.id()));
        assertEquals(new BigDecimal("7.000"), jdbc.queryForObject("""
                SELECT sum(quantity) FROM sales_return_custody WHERE disposition='DAMAGED'
                    AND return_item_id IN (SELECT id FROM return_items WHERE return_id=?)
                """, BigDecimal.class, returned.id()));
        assertThrows(ConflictException.class, () -> returns.approve(returned.id()));
        WarehouseFixture.account(jdbc, "c3-return-review@workflow.test", "FINANCE");
        WarehouseFixture.login("c3-return-review@workflow.test", "FINANCE");
        assertEquals("CREDITED", returns.approve(returned.id()).status());
        assertEquals("CREDITED", returns.approve(returned.id()).status());
        assertEquals(new BigDecimal("0.00"), billing.invoice(invoiceId, false).invoice().outstanding());
        var credit = billing.customerCredits(fixture.customer()).get(0);
        assertEquals(new BigDecimal("500.00"), credit.remaining());
        UUID later = historicalInvoice(fixture.customer(), "C3-LATER", "200.00");
        billing.applyCredit(UUID.randomUUID(), credit.id(), new Allocation(later, new BigDecimal("200.00")));
        assertEquals(new BigDecimal("300.00"), billing.customerCredits(fixture.customer()).get(0).remaining());
    }

    private void assertCapacityChecks(UUID plan, UUID vehicle, UUID product) {
        jdbc.update("UPDATE system_settings SET value='true' WHERE key='allow_vehicle_overload_override'");
        assertTrue(assertThrows(ConflictException.class, () -> delivery.dispatch(plan)).getMessage().contains("weight limit exceeded"));
        jdbc.update("UPDATE vehicles SET capacity=4,volume_capacity_m3=0.40 WHERE id=?", vehicle);
        assertTrue(assertThrows(ConflictException.class, () -> delivery.dispatch(plan)).getMessage().contains("volume limit exceeded"));
        jdbc.update("UPDATE vehicles SET capacity=3 WHERE id=?", vehicle);
        assertTrue(assertThrows(ConflictException.class, () -> delivery.dispatch(plan)).getMessage().contains("weight and volume limit exceeded"));
        jdbc.update("UPDATE vehicles SET volume_capacity_m3=NULL WHERE id=?", vehicle);
        assertTrue(assertThrows(ConflictException.class, () -> delivery.dispatch(plan)).getMessage().contains("verified vehicle load limits"));
        jdbc.update("UPDATE vehicles SET volume_capacity_m3=0.50,capacity=4,capacity_unit='lb' WHERE id=?", vehicle);
        assertTrue(assertThrows(ConflictException.class, () -> delivery.dispatch(plan)).getMessage().contains("verified vehicle load limits"));
        jdbc.update("UPDATE vehicles SET capacity_unit='kg' WHERE id=?", vehicle);
        jdbc.update("UPDATE products SET dispatch_dimensions_verified=false WHERE id=?", product);
        assertTrue(assertThrows(ConflictException.class, () -> delivery.dispatch(plan)).getMessage().contains("Verify shipment quantity"));
        assertEquals("ASSIGNED", delivery.get(plan, false).status());
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM delivery_stops WHERE plan_id=? AND (load_volume_m3 IS NOT NULL OR fulfilment_id IS NOT NULL)",
                Integer.class, plan));
        jdbc.update("UPDATE products SET dispatch_dimensions_verified=true WHERE id=?", product);
    }

    @Test
    void failedShipmentStaysHeldAndShortCloseReleasesOnlyTheUnshippedThirty() {
        var fixture = commitmentFixture("FAILED-SHIP", "1000.00");
        UUID actor = jdbc.queryForObject("SELECT id FROM users WHERE email=?", UUID.class, fixture.email());
        String[] roles = {"MANAGER", "WAREHOUSE", "DELIVERY_COORDINATOR", "DELIVERY", "FINANCE"};
        WarehouseFixture.grant(jdbc, actor, roles);
        WarehouseFixture.login(fixture.email(), roles);
        jdbc.update("UPDATE customers SET address='C1 delivery' WHERE id=?", fixture.customer());
        jdbc.update("""
                UPDATE products SET dispatch_dimensions_verified=true,weight=1,volume=0.01 WHERE id=?
                """, fixture.product());
        var draft = draft(fixture, "80");
        UUID order = draft.order().id();
        orders.confirm(order, new Confirmation(null, null), true);
        UUID shipment = UUID.randomUUID();
        shipments.pick(order, shipment, new com.distribumind.modules.sales.presentation.dto.ShipmentDtos.PickRequest(
                List.of(new IssueLine(draft.items().get(0).id(), new BigDecimal("50"))), "Customer agreed split", 1L));
        shipments.pack(order, shipment);
        UUID vehicle = jdbc.queryForObject("""
                INSERT INTO vehicles(registration_number,capacity,capacity_unit,volume_capacity_m3)
                VALUES ('C2-FAILED-VEHICLE',50,'kg',0.5) RETURNING id
                """, UUID.class);
        var plan = delivery.create(new PlanRequest(LocalDate.now(), vehicle, actor, List.of(shipment)));
        delivery.assign(plan.id());
        delivery.dispatch(plan.id());
        var balance = inventory.balances(fixture.product(), fixture.warehouse()).get(0);
        assertEquals(new BigDecimal("50.000"), balance.quantity());
        assertEquals(new BigDecimal("30.000"), balance.reservedQuantity());
        assertEquals(new BigDecimal("20.000"), balance.availableQuantity());
        delivery.finishStop(plan.id(), plan.stops().get(0).id(), new StopUpdate(StopResult.FAILED, "No consignee"));
        assertThrows(ConflictException.class, () -> delivery.complete(plan.id(), null));
        assertThrows(ConflictException.class, () -> billing.createInvoice(new InvoiceRequest(order, List.of(shipment))));
        assertEquals("SHORT_CLOSED", orders.closeRemainder(order, "Customer approved remainder cancellation", false).order().status());
        assertEquals("FAILED_HELD", shipments.forOrder(order).get(0).status());
        assertEquals(new BigDecimal("50.000"), inventory.balances(fixture.product(), fixture.warehouse()).get(0).availableQuantity());
        assertEquals(new BigDecimal("50.00"), credit.get(fixture.customer(), false).exposure());
    }

    @Test
    void confirmsWithAuditedOverridesAndIssuesPartialStockExactlyOnce() throws Exception {
        UUID user = jdbc.queryForObject("""
                INSERT INTO users (email, full_name, password_hash)
                VALUES ('manager@workflow.test', 'Test manager', 'unused fixture') RETURNING id
                """, UUID.class);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "manager@workflow.test", "n/a", List.of(new SimpleGrantedAuthority("ROLE_MANAGER"))));
        UUID customer = jdbc.queryForObject("""
                INSERT INTO customers (code, name, credit_limit, sales_rep_id, address)
                VALUES ('SALES-CREDIT', 'Customer', 10, ?, 'Original address') RETURNING id
                """, UUID.class, user);
        UUID warehouse = jdbc.queryForObject("""
                INSERT INTO warehouses (id, code, name, address, created_at, updated_at)
                VALUES (gen_random_uuid(), 'SALES-WH', 'Warehouse', 'Address', now(), now()) RETURNING id
                """, UUID.class);
        String actorEmail="manager@workflow.test";
        String[] roles={"MANAGER","WAREHOUSE","DELIVERY_COORDINATOR","DELIVERY","FINANCE"};
        WarehouseFixture.grant(jdbc,user,roles);
        WarehouseFixture.term(jdbc,warehouse,user,true);
        WarehouseFixture.login(actorEmail,roles);
        UUID unit = jdbc.queryForObject("INSERT INTO units(code,name) VALUES ('SALES','Each') RETURNING id", UUID.class);
        UUID category = jdbc.queryForObject("INSERT INTO categories(name) VALUES ('Sales') RETURNING id", UUID.class);
        UUID product = jdbc.queryForObject("""
                INSERT INTO products(sku,name,unit_id,category_id,weight,volume,dispatch_dimensions_verified)
                VALUES ('SALES-SKU','Product',?,?,2,0.25,true) RETURNING id
                """, UUID.class, unit, category);
        jdbc.update("""
                INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,updated_at,avg_cost,avg_cost_known, valuation_state,known_value)
                VALUES (gen_random_uuid(),?,?,8,now(),9,true,'KNOWN',72)
                """, product, warehouse);
        pricing.save(null, new ListRequest("Wholesale", null, null, null, true,
                List.of(new TierRequest(product, BigDecimal.ZERO, new BigDecimal("20.00")))));
        OrderDetail draft = orders.saveDraft(null, new DraftRequest(customer, warehouse, LocalDate.now(), null,
                PaymentType.CREDIT, List.of(new LineRequest(product, new BigDecimal("5"), new BigDecimal("20.00")))), false);
        UUID id = draft.order().id();
        assertEquals(new BigDecimal("80.00"), draft.order().totalAmount());
        assertThrows(ConflictException.class, () -> orders.confirm(id, new Confirmation("Promo", null), true));
        assertEquals(new BigDecimal("0.000"), inventory.balances(product, warehouse).get(0).reservedQuantity());
        assertThrows(ConflictException.class, () -> orders.confirm(id, new Confirmation("Promo","Same actor"),true));
        jdbc.update("UPDATE customers SET credit_limit=1000 WHERE id=?",customer);
        jdbc.update("UPDATE system_settings SET value='25' WHERE key='max_discount_pct'");
        assertEquals("CONFIRMED", orders.confirm(id, new Confirmation("Promo", "Approved exception"), true).order().status());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM credit_overrides WHERE sales_order_id = ?", Integer.class, id));
        var reorder = planning.saveReorderLevel(new ReorderLevelRequest(product, warehouse,
                new BigDecimal("3"), new BigDecimal("10")));
        assertTrue(reorder.lowStock());
        assertEquals(new BigDecimal("7.000"), reorder.suggestedReplenishment());

        UUID key = UUID.randomUUID();
        long originalVersion = orders.get(id, false).order().version();
        var issueLines = List.of(new IssueLine(draft.items().get(0).id(), new BigDecimal("2")));
        IssueRequest first = new IssueRequest(issueLines, originalVersion);
        assertThrows(ConflictException.class, () -> fulfilments.post(id, key, first));
        var pick = new com.distribumind.modules.sales.presentation.dto.ShipmentDtos.PickRequest(issueLines, "Partial delivery", originalVersion);
        assertEquals("PICKED", shipments.pick(id, key, pick).status());
        assertEquals(key, shipments.pick(id, key, pick).id());
        shipments.pack(id, key);
        assertEquals(new BigDecimal("8.000"), inventory.balances(product, warehouse).get(0).quantity());
        UUID vehicle = jdbc.queryForObject("""
                INSERT INTO vehicles(registration_number,capacity,capacity_unit,volume_capacity_m3)
                VALUES ('WORKFLOW-VEHICLE',3,'kg',1) RETURNING id
                """, UUID.class);
        var planRequest = new PlanRequest(LocalDate.now(), vehicle, user, List.of(key));
        var plan = delivery.create(planRequest);
        assertThrows(ConflictException.class, () -> delivery.create(planRequest));
        delivery.assign(plan.id());
        assertCapacityChecks(plan.id(), vehicle, product);
        assertEquals(new BigDecimal("8.000"), inventory.balances(product, warehouse).get(0).quantity());
        assertEquals("DISPATCHED", delivery.dispatch(plan.id()).status());
        assertEquals("DISPATCHED", delivery.dispatch(plan.id()).status());
        assertEquals(0, new BigDecimal("0.50").compareTo(jdbc.queryForObject(
                "SELECT load_volume_m3 FROM delivery_stops WHERE plan_id=?", BigDecimal.class, plan.id())));
        assertEquals("Original address", plan.stops().get(0).address());
        assertThrows(ConflictException.class, () -> billing.createInvoice(new InvoiceRequest(id, List.of(key))));
        assertThrows(ConflictException.class, () -> delivery.finishStop(plan.id(), plan.stops().get(0).id(),
                new StopUpdate(StopResult.DELIVERED, " ")));
        delivery.finishStop(plan.id(), plan.stops().get(0).id(), new StopUpdate(StopResult.DELIVERED, "POD-1"));
        assertEquals("COMPLETED", delivery.complete(plan.id(), null).status());
        assertEquals(new BigDecimal("9.000000"), fulfilments.post(id, key, first).items().get(0).unitCost());
        assertEquals(key, fulfilments.post(id, key, first).id());
        assertThrows(ConflictException.class, () -> fulfilments.post(id, UUID.randomUUID(), first));
        assertThrows(ConflictException.class, () -> fulfilments.post(id, key, new IssueRequest(issueLines, originalVersion + 1)));
        WarehouseFixture.account(jdbc, "unassigned-b1@example.test", "WAREHOUSE");
        WarehouseFixture.login("unassigned-b1@example.test", "WAREHOUSE");
        assertThrows(com.distribumind.shared.exception.NotFoundException.class, () -> fulfilments.post(id, key, first));
        WarehouseFixture.login(actorEmail, roles);
        assertNull(fulfilments.forOrder(id, false).get(0).items().get(0).unitCost());
        assertEquals("PARTIALLY_FULFILLED", orders.get(id, false).order().status());
        assertEquals(new BigDecimal("6.000"), inventory.balances(product, warehouse).get(0).quantity());
        assertEquals(new BigDecimal("3.000"), inventory.balances(product, warehouse).get(0).reservedQuantity());
        assertThrows(ConflictException.class, () -> orders.cancel(id, "Too late", false));
        UUID lastKey = UUID.randomUUID();
        var last = shipments.pick(id, lastKey, new com.distribumind.modules.sales.presentation.dto.ShipmentDtos.PickRequest(
                List.of(new IssueLine(draft.items().get(0).id(), new BigDecimal("3"))), null, null));
        shipments.pack(id, lastKey);
        jdbc.update("UPDATE vehicles SET capacity=6,volume_capacity_m3=0.75 WHERE id=?", vehicle);
        var lastPlan = delivery.create(new PlanRequest(LocalDate.now(), vehicle, user, List.of(lastKey)));
        delivery.assign(lastPlan.id());
        delivery.dispatch(lastPlan.id());
        delivery.finishStop(lastPlan.id(), lastPlan.stops().get(0).id(), new StopUpdate(StopResult.DELIVERED, "POD-2"));
        delivery.complete(lastPlan.id(), null);
        assertEquals("FULFILLED", orders.get(id, false).order().status());
        assertEquals(new BigDecimal("3.000"), inventory.balances(product, warehouse).get(0).quantity());
        assertEquals(new BigDecimal("0.000"), inventory.balances(product, warehouse).get(0).reservedQuantity());

        var firstInvoice = billing.createInvoice(new InvoiceRequest(id, List.of(key)));
        assertEquals(new BigDecimal("32.00"), firstInvoice.invoice().total());
        assertEquals(new BigDecimal("8.00"), firstInvoice.items().get(0).discount());
        assertThrows(ConflictException.class, () -> billing.createInvoice(new InvoiceRequest(id, List.of(key))));
        UUID invoiceId = firstInvoice.invoice().id();
        assertEquals("UNPAID", billing.issue(invoiceId).invoice().status());
        assertEquals(new BigDecimal("80.00"), credit.get(customer, false).exposure());

        var overpayment = new PaymentRequest(customer, LocalDate.now(), new BigDecimal("33.00"), PaymentMethod.CASH,
                null, List.of(new Allocation(invoiceId, new BigDecimal("33.00"))));
        assertThrows(ConflictException.class, () -> billing.recordPayment(UUID.randomUUID(), overpayment));
        var payment = new PaymentRequest(customer, LocalDate.now(), new BigDecimal("10.00"), PaymentMethod.TRANSFER,
                null, List.of(new Allocation(invoiceId, new BigDecimal("10.00"))));
        UUID paymentKey = UUID.randomUUID();
        assertEquals(paymentKey, billing.recordPayment(paymentKey, payment).id());
        assertEquals(paymentKey, billing.recordPayment(paymentKey, payment).id());
        assertEquals(new BigDecimal("22.00"), billing.invoice(invoiceId, false).invoice().outstanding());
        assertEquals(new BigDecimal("70.00"), credit.get(customer, false).exposure());
        assertThrows(ConflictException.class, () -> billing.voidInvoice(invoiceId, "This invoice is partially paid"));

        var secondInvoice = billing.createInvoice(new InvoiceRequest(id, List.of(last.id())));
        assertEquals(new BigDecimal("48.00"), secondInvoice.invoice().total());
        billing.issue(secondInvoice.invoice().id());
        UUID secondId = secondInvoice.invoice().id();
        UUID correction = UUID.randomUUID();
        assertThrows(ConflictException.class, () -> billing.voidInvoice(secondId, "Correct customer copy"));
        billing.requestCorrection(correction, secondId, new CorrectionRequest(null, "Correct customer copy"));
        assertThrows(ConflictException.class, () -> billing.approveCorrection(secondId, correction));
        WarehouseFixture.account(jdbc,"finance@workflow.test","FINANCE");
        WarehouseFixture.login("finance@workflow.test", "FINANCE");
        assertTrue(billing.approveCorrection(secondId, correction).applied());
        assertEquals("VOID", billing.invoice(secondId, false).invoice().status());
        WarehouseFixture.login(actorEmail, roles);
        assertEquals("DRAFT", billing.createInvoice(new InvoiceRequest(id, List.of(last.id()))).invoice().status());
        var profit = profitability.report(LocalDate.now().minusDays(1), LocalDate.now().plusDays(1));
        assertEquals(new BigDecimal("14.00"), profit.grossProfit());


        UUID fulfilmentLineId = firstInvoice.items().get(0).fulfilmentItemId();
        var returned = returns.create(new Request(invoiceId, "Wrong item",
                List.of(new RequestLine(fulfilmentLineId, BigDecimal.ONE))));
        assertThrows(ConflictException.class, () -> returns.create(new Request(invoiceId, "Excess",
                List.of(new RequestLine(fulfilmentLineId, BigDecimal.valueOf(2))))));
        returns.inspect(returned.id(), new Inspection(List.of(new InspectionLine(returned.items().get(0).id(),
                Disposition.RESTOCKABLE, warehouse, "Unopened"))));
        WarehouseFixture.login("finance@workflow.test","FINANCE");
        assertThrows(ConflictException.class, () -> returns.approve(returned.id()));
        WarehouseFixture.login(actorEmail,roles);
        assertEquals(new BigDecimal("22.00"), billing.invoice(invoiceId, false).invoice().outstanding());
        assertEquals("RECEIVED", returns.receive(returned.id()).status());
        assertEquals(new BigDecimal("4.000"), inventory.balances(product, warehouse).get(0).quantity());
        assertEquals("RECEIVED", returns.receive(returned.id()).status());
        WarehouseFixture.login("finance@workflow.test","FINANCE");
        assertEquals("CREDITED", returns.approve(returned.id()).status());
        assertEquals(new BigDecimal("6.00"), billing.invoice(invoiceId, false).invoice().outstanding());
        WarehouseFixture.login(actorEmail,roles);

        LocalDate from = LocalDate.now().minusDays(1);
        LocalDate to = LocalDate.now().plusDays(1);
        var demand = planning.demandPlan(from, to, 7, warehouse).get(0);
        assertEquals(new BigDecimal("5.000"), demand.totalDemand());
        assertEquals(new BigDecimal("2.000"), demand.actualInvoicedUnits());
        var period = new ScenarioCalculator.Period(from, to);
        var scenario = scenarios.create(new ScenarioRequest("Unit price", "PRICE_CHANGE", from + "/" + to,
                Map.of("productId", product.toString(), "newUnitPrice", "25", "volumeChangePercent", "0")));
        var calculated = scenarios.run(scenario.id());
        assertEquals("1.0.0", calculated.formulaVersion());
        assertEquals(calculated.metrics(), scenarios.run(scenario.id()).metrics());
        assertEquals(calculated.snapshotAt(), scenarios.get(scenario.id()).snapshotAt());
        assertTrue(calculated.metrics().stream().anyMatch(metric -> metric.name().equals("Invoiced revenue")
                && metric.proposedValue().compareTo(new BigDecimal("50")) == 0));
        assertFalse(calculator.calculate(ScenarioCalculator.Type.NEW_WAREHOUSE, period,
                Map.of("setupCost", 100, "monthlyRent", 20, "months", 3)).metrics().isEmpty());
        assertFalse(calculator.calculate(ScenarioCalculator.Type.LARGER_PURCHASE, period,
                Map.of("productId", product.toString(), "warehouseId", warehouse.toString(), "baselineQty", 2,
                        "baselineUnitCost", 9, "newQty", 5, "newUnitCost", 8)).metrics().isEmpty());
        assertFalse(calculator.calculate(ScenarioCalculator.Type.ADD_VEHICLES, period,
                Map.of("vehicleCount", 2, "vehicleCapacityKg", 10, "monthlyCostPerVehicle", 20)).metrics().isEmpty());
        assertFalse(calculator.calculate(ScenarioCalculator.Type.INCREASE_CREDIT, period,
                Map.of("customerId", customer.toString(), "newCreditLimit", 1200, "additionalCreditSales", 10)).metrics().isEmpty());
        assertThrows(ConflictException.class, () -> calculator.calculate(ScenarioCalculator.Type.CHANGE_SUPPLIER, period,
                Map.of("supplierId", UUID.randomUUID().toString(), "productId", product.toString(),
                        "comparisonQty", 10, "newUnitCost", 8, "newLeadDays", 2)));
        UUID supplier = jdbc.queryForObject("INSERT INTO suppliers(name) VALUES ('Scenario supplier') RETURNING id", UUID.class);
        UUID po = jdbc.queryForObject("""
                INSERT INTO purchase_orders(po_number,supplier_id,order_date,status)
                VALUES ('SCENARIO-PO',?,current_date - 1,'RECEIVED') RETURNING id
                """, UUID.class, supplier);
        UUID poLine = jdbc.queryForObject("""
                INSERT INTO purchase_order_items(purchase_order_id,product_id,quantity,unit_cost,line_total)
                VALUES (?,?,2,9,18) RETURNING id
                """, UUID.class, po, product);
        UUID receipt = jdbc.queryForObject("""
                INSERT INTO goods_receipts(id,receipt_number,purchase_order_id,received_date,warehouse_id,status,created_at,updated_at)
                VALUES (gen_random_uuid(),'SCENARIO-GR',?,current_date,?,'POSTED',now(),now()) RETURNING id
                """, UUID.class, po, warehouse);
        jdbc.update("""
                INSERT INTO goods_receipt_items(id,goods_receipt_id,purchase_order_item_id,received_quantity,accepted_quantity)
                VALUES (gen_random_uuid(),?,?,2,2)
                """, receipt, poLine);
        assertTrue(calculator.calculate(ScenarioCalculator.Type.CHANGE_SUPPLIER, period,
                Map.of("supplierId", supplier.toString(), "productId", product.toString(), "comparisonQty", 10,
                        "newUnitCost", 8, "newLeadDays", 2)).metrics().stream()
                .anyMatch(metric -> metric.name().equals("Comparable purchase spend")
                        && metric.baselineValue().compareTo(new BigDecimal("90")) == 0));

        var pendingReturn = returns.create(new Request(invoiceId, "Second returned unit",
                List.of(new RequestLine(fulfilmentLineId, BigDecimal.ONE))));
        returns.inspect(pendingReturn.id(), new Inspection(List.of(new InspectionLine(
                pendingReturn.items().get(0).id(), Disposition.RESTOCKABLE, warehouse, "Unopened"))));
        var competing = orders.saveDraft(null, new DraftRequest(customer, warehouse, LocalDate.now(), null,
                PaymentType.CREDIT, List.of(new LineRequest(product, BigDecimal.ONE, BigDecimal.ZERO))), false);
        orders.confirm(competing.order().id(), new Confirmation("Promo", null), true);
        UUID competingKey = UUID.randomUUID();
        shipments.pick(competing.order().id(), competingKey, new com.distribumind.modules.sales.presentation.dto.ShipmentDtos.PickRequest(
                List.of(new IssueLine(competing.items().get(0).id(), BigDecimal.ONE)), null, null));
        shipments.pack(competing.order().id(), competingKey);
        var competingPlan = delivery.create(new PlanRequest(LocalDate.now(), vehicle, user, List.of(competingKey)));
        delivery.assign(competingPlan.id());
        var workers = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var returnPost = workers.submit(() -> {
                WarehouseFixture.login(actorEmail, roles);
                return returns.receive(pendingReturn.id());
            });
            var fulfilPost = workers.submit(() -> {
                WarehouseFixture.login(actorEmail, roles);
                return delivery.dispatch(competingPlan.id());
            });
            assertEquals("RECEIVED", returnPost.get(10, java.util.concurrent.TimeUnit.SECONDS).status());
            assertEquals("DISPATCHED", fulfilPost.get(10, java.util.concurrent.TimeUnit.SECONDS).status());
        } finally {
            workers.shutdownNow();
        }
        assertEquals(new BigDecimal("36.000000"), inventory.balances(product, warehouse).get(0).carryingValue());
        assertEquals(new BigDecimal("0.000"), inventory.balances(product, warehouse).get(0).reservedQuantity());
        assertEquals(0, BigDecimal.ZERO.compareTo(jdbc.queryForObject("""
                SELECT sum(carrying_value_delta) FROM inventory_operations
                WHERE source_id IN (?,?) AND event IN ('ISSUE_OUT','RETURN_IN')
                """, BigDecimal.class, competingKey, pendingReturn.id())));
        assertEquals(2, jdbc.queryForObject("""
                SELECT count(*) FROM audit_events
                WHERE (action='SALES_FULFILMENT_POSTED' AND entity_id=?)
                   OR (action='RETURN_RECEIVED' AND entity_id=?)
                """, Integer.class, competingKey.toString(), pendingReturn.id().toString()));
        WarehouseFixture.login("finance@workflow.test", "FINANCE");
        assertEquals("CREDITED", returns.approve(pendingReturn.id()).status());
    }
}
