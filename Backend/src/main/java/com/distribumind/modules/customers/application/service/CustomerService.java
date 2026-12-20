package com.distribumind.modules.customers.application.service;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.customers.domain.model.Customer;
import com.distribumind.modules.customers.infrastructure.persistence.repository.CustomerRepository;
import com.distribumind.modules.customers.presentation.dto.CustomerDtos.*;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class CustomerService {
    private final CustomerRepository customers;
    private final CurrentUserFacade currentUser;
    private final AuditService audit;

    public CustomerService(CustomerRepository customers, CurrentUserFacade currentUser, AuditService audit) {
        this.customers = customers;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    public CustomerResponse create(CustomerRequest request) {
        String code = request.code().trim().toUpperCase();
        if (customers.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Customer code already exists");
        }
        boolean salesRepScoped = isSalesRepWriter();
        Customer customer = customers.save(new Customer(
                code,
                request.name().trim(),
                clean(request.contactName()),
                clean(request.phone()),
                clean(request.email()),
                clean(request.address()),
                salesRepScoped ? BigDecimal.ZERO : request.creditLimit(),
                salesRepScoped ? 30 : request.paymentTermsDays(),
                salesRepScoped ? currentUserId() : request.salesRepId()
        ));
        if (customer.getCreditLimit().signum() > 0) {
            recordCreditChange(customer, BigDecimal.ZERO);
        }
        return response(customer);
    }

    public CustomerResponse update(UUID id, CustomerRequest request) {
        Customer customer = lock(id);
        boolean salesRepScoped = isSalesRepWriter();
        if (salesRepScoped && !currentUserId().equals(customer.getSalesRepId())) {
            throw new NotFoundException("Customer not found");
        }
        if (customers.existsByCodeIgnoreCaseAndIdNot(request.code(), id)) {
            throw new ConflictException("Customer code already exists");
        }
        BigDecimal previousLimit = customer.getCreditLimit();
        customer.update(
                request.name().trim(),
                clean(request.contactName()),
                clean(request.phone()),
                clean(request.email()),
                clean(request.address()),
                salesRepScoped ? customer.getCreditLimit() : request.creditLimit(),
                salesRepScoped ? customer.getPaymentTermsDays() : request.paymentTermsDays(),
                salesRepScoped ? customer.getSalesRepId() : request.salesRepId()
        );
        recordCreditChange(customer, previousLimit);
        return response(customer);
    }

    public CustomerResponse setActive(UUID id, boolean active) {
        Customer customer = lock(id);
        customer.setActive(active);
        return response(customer);
    }

    public CustomerResponse changeCreditLimit(UUID id, BigDecimal limit) {
        Customer customer = lock(id);
        BigDecimal previousLimit = customer.getCreditLimit();
        customer.setCreditLimit(limit);
        recordCreditChange(customer, previousLimit);
        return response(customer);
    }

    @Transactional(readOnly = true)
    public java.util.List<UUID> assignedCustomerIds(UUID salesRepId) {
        return customers.assignedCustomerIds(salesRepId);
    }

    public CustomerResponse lockForOrdering(UUID id) {
        return response(lock(id));
    }

    @Transactional(readOnly = true)
    public CustomerResponse getForOrdering(UUID id) {
        return response(customers.findById(id).orElseThrow(() -> new NotFoundException("Customer not found")));
    }

    @Transactional(readOnly = true)
    public CustomerResponse get(UUID id) {
        return response(find(id));
    }

    @Transactional(readOnly = true)
    public Page<CustomerResponse> list(String query, Pageable pageable) {
        return list(query, false, pageable);
    }

    @Transactional(readOnly = true)
    public Page<CustomerResponse> list(String query, boolean activeOnly, Pageable pageable) {
        String value = query == null || query.isBlank() ? null : query.trim();
        boolean scoped = isSalesRepScoped();
        if (scoped || activeOnly) {
            return customers.findVisible(scoped ? currentUserId() : null, value, scoped, activeOnly, pageable)
                    .map(this::response);
        }

        Page<Customer> page;
        if (value == null) {
            page = customers.findAll(pageable);
        } else {
            page = customers.findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(
                    value, value, pageable);
        }
        return page.map(this::response);
    }

    private Customer find(UUID id) {
        if (isSalesRepScoped()) {
            return customers.findByIdAndSalesRepId(id, currentUserId())
                    .orElseThrow(() -> new NotFoundException("Customer not found"));
        }
        return customers.findById(id)
                .orElseThrow(() -> new NotFoundException("Customer not found"));
    }

    private boolean isSalesRepScoped() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        Set<String> authorities = authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .collect(java.util.stream.Collectors.toSet());
        boolean salesRep = authorities.contains("ROLE_SALES_REP");
        boolean hasGlobalCustomerAccess = authorities.stream().anyMatch(Set.of(
                "ROLE_ADMIN", "ROLE_MANAGER", "ROLE_FINANCE", "ROLE_PURCHASING", "ROLE_SUPER_ADMIN"
        )::contains);
        return salesRep && !hasGlobalCustomerAccess;
    }

    private boolean isSalesRepWriter() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return false;
        Set<String> roles = auth.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .collect(java.util.stream.Collectors.toSet());
        return roles.contains("ROLE_SALES_REP") && !roles.contains("ROLE_MANAGER") && !roles.contains("ROLE_SUPER_ADMIN");
    }

    private Customer lock(UUID id) {
        return customers.findForUpdate(id).orElseThrow(() -> new NotFoundException("Customer not found"));
    }

    private void recordCreditChange(Customer customer, BigDecimal previous) {
        BigDecimal current = customer.getCreditLimit();
        if (current.compareTo(previous) != 0) {
            audit.record(currentUser.currentUserId().orElse(null), "CUSTOMER_CREDIT_LIMIT_CHANGED",
                    "CUSTOMER", customer.getId().toString(),
                    "Credit limit changed from " + previous.toPlainString() + " to " + current.toPlainString());
        }
    }

    private UUID currentUserId() {
        return currentUser.currentUserId()
                .orElseThrow(() -> new IllegalStateException("Authenticated user id is unavailable"));
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private CustomerResponse response(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getCode(),
                customer.getName(),
                customer.getContactName(),
                customer.getPhone(),
                customer.getEmail(),
                customer.getAddress(),
                customer.getCreditLimit(),
                customer.getPaymentTermsDays(),
                customer.getSalesRepId(),
                customer.isActive()
        );
    }
}
