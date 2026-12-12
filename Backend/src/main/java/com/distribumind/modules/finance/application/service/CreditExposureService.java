package com.distribumind.modules.finance.application.service;

import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.finance.infrastructure.persistence.ReceivablesRepository;
import com.distribumind.modules.sales.api.SalesCommitmentReader;
import com.distribumind.shared.exception.NotFoundException;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreditExposureService {
    private final CustomerService customers;
    private final SalesCommitmentReader commitments;
    private final ReceivablesRepository receivables;
    private final CurrentUserFacade currentUser;

    public CreditExposureService(CustomerService customers, SalesCommitmentReader commitments,
                                 ReceivablesRepository receivables, CurrentUserFacade currentUser) {
        this.customers = customers;
        this.commitments = commitments;
        this.receivables = receivables;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Exposure get(UUID customerId, boolean scoped) {
        var customer = customers.get(customerId);
        if (scoped && !currentUser.currentUserId().orElseThrow().equals(customer.salesRepId())) {
            throw new NotFoundException("Customer not found");
        }

        var invoices = receivables.issuedForCustomer(customerId);
        var billedByOrder = new HashMap<UUID, BigDecimal>();
        BigDecimal unpaid = BigDecimal.ZERO;
        for (var invoice : invoices) {
            unpaid = unpaid.add(invoice.outstanding());
            if (invoice.orderId() != null) billedByOrder.merge(invoice.orderId(), invoice.total(), BigDecimal::add);
        }
        BigDecimal unbilled = commitments.confirmedForCustomer(customerId).stream()
                .map(order -> order.total().subtract(billedByOrder.getOrDefault(order.orderId(), BigDecimal.ZERO))
                        .subtract(order.prepaid())
                        .max(BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = unpaid.add(unbilled);
        return new Exposure(customerId, customer.creditLimit(), unpaid, unbilled, total,
                customer.creditLimit().subtract(total));
    }

    public record Exposure(UUID customerId, BigDecimal creditLimit, BigDecimal unpaidInvoices,
                           BigDecimal uninvoicedCommitments, BigDecimal exposure, BigDecimal remainingCredit) {}
}
