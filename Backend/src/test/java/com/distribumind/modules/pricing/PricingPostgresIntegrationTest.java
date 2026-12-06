package com.distribumind.modules.pricing;

import static com.distribumind.modules.pricing.presentation.dto.PriceListDtos.*;
import static org.junit.jupiter.api.Assertions.*;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.application.service.CurrentUserService;
import com.distribumind.modules.catalog.application.service.CatalogService;
import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.pricing.application.service.PricingService;
import com.distribumind.modules.pricing.infrastructure.persistence.PriceListRepository;
import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
@Import({PricingService.class, PriceListRepository.class, CustomerService.class,
        CatalogService.class, AuditService.class, CurrentUserService.class})
@Testcontainers(disabledWithoutDocker = true)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PricingPostgresIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");
    private static final LocalDate DATE = LocalDate.of(2026, 12, 6);

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired PricingService pricing;

    @Test
    void resolvesCustomerPriceBeforeGeneralAndUsesHighestQualifyingTier() {
        UUID product = product();
        UUID customer = jdbc.queryForObject("""
                INSERT INTO customers (code, name)
                VALUES ('PRICE-CUSTOMER', 'Price customer') RETURNING id
                """, UUID.class);
        var general = pricing.save(null, new ListRequest("General", null, DATE, DATE, true,
                List.of(tier(product, "0", "20.00"), tier(product, "10", "15.00"))));
        var specific = pricing.save(null, new ListRequest("Customer", customer, DATE, DATE, true,
                List.of(tier(product, "5", "19.00"))));

        assertEquals(general.priceList().id(),
                pricing.quote(customer, product, new BigDecimal("4"), DATE, false).priceListId());
        assertEquals(new BigDecimal("15.00"), pricing.quote(null, product, BigDecimal.TEN, DATE, false).unitPrice());
        assertEquals(specific.priceList().id(), pricing.quote(customer, product, BigDecimal.TEN, DATE, false).priceListId());
    }

    @Test
    void rejectsSamePriorityOverlapAndRollsBackTheChange() {
        UUID product = product();
        var first = pricing.save(null, new ListRequest("First", null, DATE, DATE, true,
                List.of(tier(product, "0", "20.00"))));
        assertThrows(ConflictException.class, () -> pricing.save(null,
                new ListRequest("Overlap", null, null, DATE, true, List.of(tier(product, "100", "1.00")))));
        var later = pricing.save(null, new ListRequest("Later", null, DATE.plusDays(1), null, true,
                List.of(tier(product, "0", "21.00"))));
        assertEquals(first.priceList().id(), pricing.quote(null, product, BigDecimal.TEN, DATE, false).priceListId());
        assertEquals(later.priceList().id(), pricing.quote(null, product, BigDecimal.TEN, DATE.plusDays(1), false).priceListId());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM price_lists WHERE name = 'Overlap'", Integer.class));
    }

    private UUID product() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UUID unit = jdbc.queryForObject("""
                INSERT INTO units (code, name) VALUES (?, 'Each') RETURNING id
                """, UUID.class, suffix);
        UUID category = jdbc.queryForObject("INSERT INTO categories (name) VALUES (?) RETURNING id", UUID.class, suffix);
        return jdbc.queryForObject("""
                INSERT INTO products (sku, name, unit_id, category_id)
                VALUES (?, 'Price product', ?, ?) RETURNING id
                """, UUID.class, suffix, unit, category);
    }

    private TierRequest tier(UUID product, String quantity, String price) {
        return new TierRequest(product, new BigDecimal(quantity), new BigDecimal(price));
    }
}
