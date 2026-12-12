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
        FulfilmentService.class, FulfilmentRepository.class, PricingService.class, PriceListRepository.class,
        CreditExposureService.class, SalesCommitmentRepository.class, ReceivablesRepository.class,
        BillingService.class, BillingRepository.class, SalesBillingRepository.class,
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
        String[] roles={"MANAGER","WAREHOUSE","DELIVERY_COORDINATOR","DELIVERY"};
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
        var last = fulfilments.post(id, UUID.randomUUID(),
                new IssueRequest(List.of(new IssueLine(draft.items().get(0).id(), new BigDecimal("3")))));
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
        assertEquals("VOID", billing.voidInvoice(secondInvoice.invoice().id(), "Correct customer copy").invoice().status());
        assertEquals("DRAFT", billing.createInvoice(new InvoiceRequest(id, List.of(last.id()))).invoice().status());
        var profit = profitability.report(LocalDate.now().minusDays(1), LocalDate.now().plusDays(1));
        assertEquals(new BigDecimal("14.00"), profit.grossProfit());


        UUID vehicle = jdbc.queryForObject("""
                INSERT INTO vehicles(registration_number,capacity,capacity_unit,volume_capacity_m3)
                VALUES ('WORKFLOW-VEHICLE',9,'kg',2) RETURNING id
                """, UUID.class);
        var planRequest = new PlanRequest(LocalDate.now(), vehicle, user, List.of(id));
        var plan = delivery.create(planRequest);
        assertThrows(ConflictException.class, () -> delivery.create(planRequest));
        delivery.assign(plan.id());
        jdbc.update("UPDATE system_settings SET value='true' WHERE key='allow_vehicle_overload_override'");
        assertTrue(assertThrows(ConflictException.class, () -> delivery.dispatch(plan.id()))
                .getMessage().contains("weight limit exceeded"));
        jdbc.update("UPDATE vehicles SET capacity=11, volume_capacity_m3=1 WHERE id=?", vehicle);
        assertTrue(assertThrows(ConflictException.class, () -> delivery.dispatch(plan.id()))
                .getMessage().contains("volume limit exceeded"));
        jdbc.update("UPDATE vehicles SET capacity=9 WHERE id=?", vehicle);
        assertTrue(assertThrows(ConflictException.class, () -> delivery.dispatch(plan.id()))
                .getMessage().contains("weight and volume limit exceeded"));
        jdbc.update("UPDATE vehicles SET volume_capacity_m3=NULL WHERE id=?", vehicle);
        assertTrue(assertThrows(ConflictException.class, () -> delivery.dispatch(plan.id()))
                .getMessage().contains("verified vehicle load limits"));
        jdbc.update("UPDATE vehicles SET volume_capacity_m3=1.25,capacity=10,capacity_unit='lb' WHERE id=?", vehicle);
        assertTrue(assertThrows(ConflictException.class, () -> delivery.dispatch(plan.id()))
                .getMessage().contains("verified vehicle load limits"));
        jdbc.update("UPDATE vehicles SET capacity_unit='kg' WHERE id=?", vehicle);
        jdbc.update("UPDATE products SET dispatch_dimensions_verified=false WHERE id=?", product);
        assertTrue(assertThrows(ConflictException.class, () -> delivery.dispatch(plan.id()))
                .getMessage().contains("Verify shipment quantity"));
        assertEquals("ASSIGNED", delivery.get(plan.id(), false).status());
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM delivery_stops WHERE plan_id=? AND load_volume_m3 IS NOT NULL", Integer.class, plan.id()));
        jdbc.update("UPDATE products SET dispatch_dimensions_verified=true WHERE id=?", product);
        assertEquals("DISPATCHED", delivery.dispatch(plan.id()).status());
        assertEquals(0, new BigDecimal("1.25").compareTo(jdbc.queryForObject(
                "SELECT load_volume_m3 FROM delivery_stops WHERE plan_id=?", BigDecimal.class, plan.id())));
        assertEquals("Original address", plan.stops().get(0).address());
        delivery.finishStop(plan.id(), plan.stops().get(0).id(), new StopUpdate(StopResult.DELIVERED, "POD-1"));
        assertEquals("COMPLETED", delivery.complete(plan.id(), null).status());

        UUID fulfilmentLineId = firstInvoice.items().get(0).fulfilmentItemId();
        var returned = returns.create(new Request(invoiceId, "Wrong item",
                List.of(new RequestLine(fulfilmentLineId, BigDecimal.ONE))));
        assertThrows(ConflictException.class, () -> returns.create(new Request(invoiceId, "Excess",
                List.of(new RequestLine(fulfilmentLineId, BigDecimal.valueOf(2))))));
        returns.inspect(returned.id(), new Inspection(List.of(new InspectionLine(returned.items().get(0).id(),
                Disposition.RESTOCKABLE, warehouse, "Unopened"))));
        WarehouseFixture.account(jdbc,"finance@workflow.test","FINANCE");
        WarehouseFixture.login("finance@workflow.test","FINANCE");
        returns.approve(returned.id());
        WarehouseFixture.login(actorEmail,roles);
        assertEquals(new BigDecimal("6.00"), billing.invoice(invoiceId, false).invoice().outstanding());
        assertEquals("RECEIVED", returns.receive(returned.id()).status());
        assertEquals(new BigDecimal("4.000"), inventory.balances(product, warehouse).get(0).quantity());
        assertThrows(ConflictException.class, () -> returns.receive(returned.id()));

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
        WarehouseFixture.login("finance@workflow.test", "FINANCE");
        returns.approve(pendingReturn.id());
        WarehouseFixture.login(actorEmail, roles);
        var competing = orders.saveDraft(null, new DraftRequest(customer, warehouse, LocalDate.now(), null,
                PaymentType.CREDIT, List.of(new LineRequest(product, BigDecimal.ONE, BigDecimal.ZERO))), false);
        orders.confirm(competing.order().id(), new Confirmation("Promo", null), true);
        UUID competingKey = UUID.randomUUID();
        var workers = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var returnPost = workers.submit(() -> {
                WarehouseFixture.login(actorEmail, roles);
                return returns.receive(pendingReturn.id());
            });
            var fulfilPost = workers.submit(() -> {
                WarehouseFixture.login(actorEmail, roles);
                return fulfilments.post(competing.order().id(), competingKey, new IssueRequest(List.of(
                        new IssueLine(competing.items().get(0).id(), BigDecimal.ONE))));
            });
            assertEquals("RECEIVED", returnPost.get(10, java.util.concurrent.TimeUnit.SECONDS).status());
            assertEquals("POSTED", fulfilPost.get(10, java.util.concurrent.TimeUnit.SECONDS).status());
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
    }
}
