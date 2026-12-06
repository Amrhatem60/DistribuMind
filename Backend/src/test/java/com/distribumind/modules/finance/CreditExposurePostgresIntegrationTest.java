package com.distribumind.modules.finance;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.application.service.CurrentUserService;
import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.finance.application.service.CreditExposureService;
import com.distribumind.modules.finance.infrastructure.persistence.ReceivablesRepository;
import com.distribumind.modules.sales.infrastructure.persistence.SalesCommitmentRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({CreditExposureService.class, ReceivablesRepository.class, SalesCommitmentRepository.class,
        CustomerService.class, CurrentUserService.class, AuditService.class})
@Testcontainers(disabledWithoutDocker = true)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CreditExposurePostgresIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired CreditExposureService credit;
    @Autowired CustomerService customers;

    @Test
    void countsIssuedBalancesAndUninvoicedCommitmentsExactlyOnce() {
        UUID customer = jdbc.queryForObject("""
                INSERT INTO customers (code, name, credit_limit)
                VALUES ('EXPOSURE', 'Exposure customer', 300) RETURNING id
                """, UUID.class);
        UUID confirmed = order("CONFIRMED-1", "CONFIRMED", customer);
        order("DRAFT-1", "DRAFT", customer);
        UUID issued = invoice("ISSUED-1", "PARTIALLY_PAID", customer, confirmed, 60);
        invoice("VOID-1", "VOID", customer, confirmed, 10);
        invoice("DRAFT-1", "DRAFT", customer, confirmed, 10);
        UUID payment = jdbc.queryForObject("""
                INSERT INTO payments (payment_number, customer_id, payment_date, amount)
                VALUES ('PAY-1', ?, current_date, 20) RETURNING id
                """, UUID.class, customer);
        jdbc.update("INSERT INTO payment_allocations (payment_id, invoice_id, allocated_amount) VALUES (?, ?, 20)",
                payment, issued);
        jdbc.update("INSERT INTO credit_notes (credit_note_number, invoice_id, amount) VALUES ('CN-1', ?, 5)", issued);

        var result = credit.get(customer, false);
        assertEquals(new BigDecimal("35.00"), result.unpaidInvoices());
        assertEquals(new BigDecimal("40.00"), result.uninvoicedCommitments());
        assertEquals(new BigDecimal("75.00"), result.exposure());
        assertEquals(new BigDecimal("225.00"), result.remainingCredit());
        customers.changeCreditLimit(customer, new BigDecimal("250.00"));
        assertEquals(new BigDecimal("175.00"), credit.get(customer, false).remainingCredit());
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM audit_events
                WHERE action = 'CUSTOMER_CREDIT_LIMIT_CHANGED' AND entity_id = ?
                """, Integer.class, customer.toString()));
    }

    private UUID order(String number, String status, UUID customer) {
        return jdbc.queryForObject("""
                INSERT INTO sales_orders (order_number, customer_id, order_date, status, total_amount)
                VALUES (?, ?, current_date, ?, 100) RETURNING id
                """, UUID.class, number, customer, status);
    }

    private UUID invoice(String number, String status, UUID customer, UUID order, int amount) {
        return jdbc.queryForObject("""
                INSERT INTO invoices (invoice_number, customer_id, sales_order_id, issue_date, due_date, status, total_amount)
                VALUES (?, ?, ?, current_date, current_date, ?, ?) RETURNING id
                """, UUID.class, number, customer, order, status, amount);
    }
}
