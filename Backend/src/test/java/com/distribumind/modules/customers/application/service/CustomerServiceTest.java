package com.distribumind.modules.customers.application.service;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.customers.domain.model.Customer;
import com.distribumind.modules.customers.infrastructure.persistence.repository.CustomerRepository;
import com.distribumind.modules.customers.presentation.dto.CustomerDtos.CustomerRequest;
import com.distribumind.shared.exception.NotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {
    @Mock
    private CustomerRepository customers;
    @Mock
    private CurrentUserFacade currentUser;
    @Mock
    private AuditService audit;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void salesRepListUsesAnOwnerScopedRepositoryQuery() {
        UUID salesRepId = UUID.randomUUID();
        CustomerService service = salesRepService(salesRepId);
        PageRequest pageable = PageRequest.of(0, 20);
        when(customers.findVisible(salesRepId, "acme", true, false, pageable))
                .thenReturn(Page.empty(pageable));

        service.list(" acme ", pageable);

        verify(customers).findVisible(salesRepId, "acme", true, false, pageable);
        verify(customers, never()).findAll(any(PageRequest.class));
    }

    @Test
    void salesRepCannotReadCustomerAssignedToAnotherUser() {
        UUID salesRepId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        CustomerService service = salesRepService(salesRepId);
        when(customers.findByIdAndSalesRepId(customerId, salesRepId))
                .thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.get(customerId));

        verify(customers, never()).findById(customerId);
    }

    @Test
    void aFinanceSalesRepCannotUseTheSalesRepEditPermissionOnAnotherRepsCustomer() {
        UUID actor = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        when(currentUser.currentUserId()).thenReturn(Optional.of(actor));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "mixed@example.test", "n/a", List.of(new SimpleGrantedAuthority("ROLE_SALES_REP"),
                new SimpleGrantedAuthority("ROLE_FINANCE"))));
        var customer = new Customer("C-1", "Customer", null, null, null, null,
                BigDecimal.TEN, 30, UUID.randomUUID());
        when(customers.findForUpdate(id)).thenReturn(Optional.of(customer));
        var service = new CustomerService(customers, currentUser, audit);
        var request = new CustomerRequest("C-1", "Changed", null, null, null, null,
                BigDecimal.ZERO, 0, null);

        assertThrows(NotFoundException.class, () -> service.update(id, request));
        assertEquals("Customer", customer.getName());
    }

    @Test
    void salesRepCannotAssignCustomerOrSetItsCreditTerms() {
        UUID salesRepId = UUID.randomUUID();
        UUID otherRepId = UUID.randomUUID();
        CustomerService service = salesRepService(salesRepId);
        when(customers.existsByCodeIgnoreCase("C-1")).thenReturn(false);
        when(customers.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));
        CustomerRequest request = new CustomerRequest(
                "C-1", "Customer", null, null, null, null,
                new BigDecimal("9000.00"), 90, otherRepId);

        service.create(request);

        ArgumentCaptor<Customer> saved = ArgumentCaptor.forClass(Customer.class);
        verify(customers).save(saved.capture());
        assertEquals(salesRepId, saved.getValue().getSalesRepId());
        assertEquals(BigDecimal.ZERO, saved.getValue().getCreditLimit());
        assertEquals(30, saved.getValue().getPaymentTermsDays());
    }

    private CustomerService salesRepService(UUID salesRepId) {
        when(currentUser.currentUserId()).thenReturn(Optional.of(salesRepId));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "rep@example.test",
                        "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_SALES_REP"))
                )
        );
        return new CustomerService(customers, currentUser, audit);
    }
}
