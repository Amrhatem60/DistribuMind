package com.distribumind.modules.finance.application.service;

import static com.distribumind.modules.finance.presentation.dto.BillingDtos.*;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.finance.infrastructure.persistence.BillingRepository;
import com.distribumind.modules.finance.api.ReturnBilling;
import com.distribumind.modules.sales.api.SalesBilling;
import com.distribumind.shared.document.DocumentNumberService;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class BillingService implements ReturnBilling {
    private final BillingRepository billing;
    private final SalesBilling sales;
    private final CustomerService customers;
    private final DocumentNumberService numbers;
    private final AuditService audit;
    private final CurrentUserFacade user;

    public BillingService(BillingRepository billing, SalesBilling sales, CustomerService customers,
                          DocumentNumberService numbers, AuditService audit, CurrentUserFacade user) {
        this.billing = billing;
        this.sales = sales;
        this.customers = customers;
        this.numbers = numbers;
        this.audit = audit;
        this.user = user;
    }

    @Transactional(readOnly = true)
    public List<Invoice> invoices(boolean scoped, int page, int size) {
        return billing.invoices(scoped ? customers.assignedCustomerIds(actor()) : null, page, size);
    }

    @Transactional(readOnly = true)
    public List<Invoice> openInvoices(UUID customerId) {
        return billing.openInvoices(customerId);
    }

    @Transactional(readOnly = true)
    public InvoiceDetail invoice(UUID id, boolean scoped) {
        Invoice invoice = findInvoice(id, false);
        if (scoped && !actor().equals(customers.getForOrdering(invoice.customerId()).salesRepId())) {
            throw new NotFoundException("Invoice not found");
        }
        return scoped ? new InvoiceDetail(invoice,billing.invoiceLines(invoice.id()),List.of()) : detail(invoice);
    }

    public InvoiceDetail createInvoice(InvoiceRequest request) {
        var order = sales.read(request.salesOrderId(), true);
        var selected = new HashSet<>(request.fulfilmentIds());
        var items = order.items().stream().filter(item -> selected.contains(item.fulfilmentId())).toList();
        if (items.stream().map(SalesBilling.BillableLine::fulfilmentId).distinct().count() != selected.size()) {
            throw new ConflictException("Every selected fulfilment must be posted against this sales order");
        }
        for (var item : items) {
            if (billing.fulfilmentAlreadyBilled(item.id())) {
                throw new ConflictException("This fulfilment is already on an active invoice");
            }
        }
        List<InvoiceLine> lines = items.stream().map(this::priceInvoiceLine).toList();
        BigDecimal total = lines.stream().map(InvoiceLine::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        LocalDate today = businessDate();
        int terms = customers.getForOrdering(order.customerId()).paymentTermsDays();
        UUID id = UUID.randomUUID();
        billing.createInvoice(id, numbers.next("INVOICE", "INV", today), order.customerId(),
                request.salesOrderId(), today, today.plusDays(terms), total, lines);
        return detail(findInvoice(id, false));
    }

    public InvoiceDetail issue(UUID id) {
        var invoice = findInvoice(id, true);
        if (!"DRAFT".equals(invoice.status())) throw new ConflictException("Only a draft invoice can be issued");
        applyInvoicedQuantity(invoice, false);
        LocalDate today = businessDate();
        int terms = customers.getForOrdering(invoice.customerId()).paymentTermsDays();
        billing.issue(id, today, today.plusDays(terms), invoice.total().signum() == 0 ? "PAID" : "UNPAID");
        record("INVOICE_ISSUED", "INVOICE", id, "Invoice " + invoice.number() + " issued");
        return detail(findInvoice(id, false));
    }

    public InvoiceDetail voidInvoice(UUID id, String reason) {
        var invoice = findInvoice(id, true);
        if ("VOID".equals(invoice.status()) || invoice.allocated().signum() != 0
                || invoice.approvedCredits().signum() != 0) {
            throw new ConflictException("An invoice with payments or approved credits cannot be voided");
        }
        if (!"DRAFT".equals(invoice.status())) applyInvoicedQuantity(invoice, true);
        billing.voidInvoice(id);
        record("INVOICE_VOIDED", "INVOICE", id, reason.strip());
        return detail(findInvoice(id, false));
    }

    @Transactional(readOnly = true)
    public List<Payment> payments(int page, int size) {
        return billing.payments(page, size);
    }

    @Transactional(readOnly = true)
    public Payment payment(UUID id) {
        return billing.payment(id).orElseThrow(() -> new NotFoundException("Payment not found"));
    }

    public Payment recordPayment(UUID key, PaymentRequest request) {
        var previous = billing.payment(key);
        if (previous.isPresent()) return requireSamePayment(previous.get(), request);
        List<Allocation> allocations = request.allocations().stream().sorted(Comparator.comparing(Allocation::invoiceId)).toList();
        var byInvoice = new HashMap<UUID, Invoice>();
        BigDecimal allocated = BigDecimal.ZERO;
        for (Allocation allocation : allocations) {
            var invoice = findInvoice(allocation.invoiceId(), true);
            if (byInvoice.putIfAbsent(invoice.id(), invoice) != null) {
                throw new ConflictException("An invoice can appear only once per payment");
            }
            allocated = allocated.add(allocation.amount());
        }
        previous = billing.payment(key);
        if (previous.isPresent()) return requireSamePayment(previous.get(), request);
        if (allocated.compareTo(request.amount()) != 0) {
            throw new ConflictException("Allocate the full payment amount to open invoices");
        }
        for (Allocation allocation : allocations) {
            var invoice = byInvoice.get(allocation.invoiceId());
            if (!invoice.customerId().equals(request.customerId())) throw new ConflictException("Invoice belongs to a different customer");
            if (allocation.amount().compareTo(invoice.outstanding()) > 0) {
                throw new ConflictException("Allocation exceeds the outstanding invoice balance");
            }
        }
        String number = numbers.next("PAYMENT", "PAY", request.paymentDate());
        billing.createPayment(key, number, request);
        allocations.forEach(allocation -> billing.recordAllocation(key, byInvoice.get(allocation.invoiceId()), allocation.amount()));
        record("PAYMENT_ALLOCATED", "PAYMENT", key, "Payment " + number + " allocated");
        return payment(key);
    }

    @Override
    public InvoicedSale lockIssuedSale(UUID invoiceId) {
        return issuedSale(findInvoice(invoiceId, true));
    }

    @Override
    @Transactional(readOnly = true)
    public InvoicedSale issuedSale(UUID invoiceId) {
        return issuedSale(findInvoice(invoiceId, false));
    }

    @Override
    @Transactional(readOnly = true)
    public List<InvoiceReference> issuedSales(UUID actor,int page, int size) {
        return billing.issuedSales(actor,page,size);
    }

    private InvoicedSale issuedSale(Invoice invoice) {
        if (List.of("DRAFT", "VOID").contains(invoice.status()) || invoice.salesOrderId() == null) {
            throw new ConflictException("Returns require an issued sales invoice");
        }
        return new InvoicedSale(invoice.customerId(), invoice.salesOrderId(), billing.invoiceLines(invoice.id()).stream()
                .filter(line -> line.fulfilmentItemId() != null)
                .map(line -> new InvoicedLine(line.fulfilmentItemId(), line.quantity(), line.total())).toList());
    }

    @Override
    public void creditReturn(UUID invoiceId, UUID returnId, BigDecimal amount) {
        var invoice = findInvoice(invoiceId, true);
        String number = numbers.next("CREDIT_NOTE", "CN", businessDate());
        billing.createCreditNote(number, invoiceId, returnId, amount);
        String status = amount.compareTo(invoice.outstanding()) >= 0 ? "PAID" : "PARTIALLY_PAID";
        billing.updateCreditStatus(invoiceId, status);
        record("CREDIT_NOTE_APPROVED", "INVOICE", invoiceId, "Credit note " + number + " approved");
    }

    private Payment requireSamePayment(Payment prior, PaymentRequest request) {
        var amounts = request.allocations().stream().collect(Collectors.groupingBy(Allocation::invoiceId));
        boolean matches = prior.customerId().equals(request.customerId())
                && prior.paymentDate().equals(request.paymentDate())
                && prior.amount().compareTo(request.amount()) == 0
                && prior.method().equals(request.method().name())
                && java.util.Objects.equals(prior.reference(), request.reference() == null ? null : request.reference().strip())
                && prior.allocations().size() == request.allocations().size()
                && prior.allocations().stream().allMatch(allocation -> {
                    var requested = amounts.get(allocation.invoiceId());
                    return requested != null && requested.size() == 1
                            && requested.get(0).amount().compareTo(allocation.amount()) == 0;
                });
        if (!matches) throw new ConflictException("This idempotency key was used for a different payment");
        return prior;
    }

    private InvoiceLine priceInvoiceLine(SalesBilling.BillableLine item) {
        BigDecimal before = item.previousQuantity();
        BigDecimal after = before.add(item.quantity());
        BigDecimal net = prorate(item.orderLineNet(), after, item.orderedQuantity())
                .subtract(prorate(item.orderLineNet(), before, item.orderedQuantity()));
        BigDecimal discount = prorate(item.orderLineDiscount(), after, item.orderedQuantity())
                .subtract(prorate(item.orderLineDiscount(), before, item.orderedQuantity()));
        return new InvoiceLine(item.id(), item.productId(), item.quantity(), item.unitPrice(), discount, net);
    }

    private BigDecimal prorate(BigDecimal full, BigDecimal quantity, BigDecimal total) {
        return full.multiply(quantity).divide(total, 2, RoundingMode.HALF_UP);
    }

    private void applyInvoicedQuantity(Invoice invoice, boolean reversing) {
        if (invoice.salesOrderId() == null) throw new ConflictException("An invoice must reference a sales order");
        var posted = sales.read(invoice.salesOrderId(), true).items().stream()
                .collect(Collectors.toMap(SalesBilling.BillableLine::id, Function.identity()));
        for (InvoiceLine line : billing.invoiceLines(invoice.id())) {
            var source = posted.get(line.fulfilmentItemId());
            if (source == null) throw new ConflictException("Invoice line has no posted fulfilment source");
            sales.applyInvoicedQuantity(source.orderItemId(), reversing ? line.quantity().negate() : line.quantity());
        }
    }

    private Invoice findInvoice(UUID id, boolean lock) {
        return billing.invoice(id, lock).orElseThrow(() -> new NotFoundException("Invoice not found"));
    }

    private InvoiceDetail detail(Invoice invoice) {
        return new InvoiceDetail(invoice, billing.invoiceLines(invoice.id()),billing.paymentHistory(invoice.id()));
    }

    private LocalDate businessDate() {
        return LocalDate.now(ZoneId.of("Africa/Cairo"));
    }

    private UUID actor() {
        return user.currentUserId().orElseThrow();
    }

    private void record(String action, String type, UUID id, String detail) {
        audit.record(actor(), action, type, id.toString(), detail);
    }
}
