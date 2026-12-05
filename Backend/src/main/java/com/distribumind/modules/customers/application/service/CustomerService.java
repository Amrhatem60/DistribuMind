package com.distribumind.modules.customers.application.service;

import com.distribumind.modules.customers.domain.model.Customer;
import com.distribumind.modules.customers.infrastructure.persistence.repository.CustomerRepository;
import com.distribumind.modules.customers.presentation.dto.CustomerDtos.*;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class CustomerService {
    private final CustomerRepository customers;

    public CustomerService(CustomerRepository customers) {
        this.customers = customers;
    }

    public CustomerResponse create(CustomerRequest request) {
        String code = request.code().trim().toUpperCase();
        if (customers.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Customer code already exists");
        }
        Customer customer = customers.save(new Customer(
                code,
                request.name().trim(),
                clean(request.contactName()),
                clean(request.phone()),
                clean(request.email()),
                clean(request.address()),
                request.creditLimit(),
                request.paymentTermsDays(),
                request.salesRepId()
        ));
        return response(customer);
    }

    public CustomerResponse update(UUID id, CustomerRequest request) {
        Customer customer = find(id);
        if (customers.existsByCodeIgnoreCaseAndIdNot(request.code(), id)) {
            throw new ConflictException("Customer code already exists");
        }
        customer.update(
                request.name().trim(),
                clean(request.contactName()),
                clean(request.phone()),
                clean(request.email()),
                clean(request.address()),
                request.creditLimit(),
                request.paymentTermsDays(),
                request.salesRepId()
        );
        return response(customer);
    }

    public CustomerResponse setActive(UUID id, boolean active) {
        Customer customer = find(id);
        customer.setActive(active);
        return response(customer);
    }

    @Transactional(readOnly = true)
    public CustomerResponse get(UUID id) {
        return response(find(id));
    }

    @Transactional(readOnly = true)
    public Page<CustomerResponse> list(String query, Pageable pageable) {
        Page<Customer> page;
        if (query == null || query.isBlank()) {
            page = customers.findAll(pageable);
        } else {
            String value = query.trim();
            page = customers.findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(
                    value, value, pageable);
        }
        return page.map(this::response);
    }

    private Customer find(UUID id) {
        return customers.findById(id)
                .orElseThrow(() -> new NotFoundException("Customer not found"));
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
