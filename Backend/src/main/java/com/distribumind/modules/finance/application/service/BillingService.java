package com.distribumind.modules.finance.application.service;

import static com.distribumind.modules.finance.presentation.dto.BillingDtos.*;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.finance.infrastructure.persistence.BillingRepository;
import com.distribumind.modules.finance.infrastructure.persistence.SettlementRepository;
import com.distribumind.modules.finance.api.ReturnBilling;
import com.distribumind.modules.sales.api.SalesBilling;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.distribumind.shared.approval.IndependentApproval;
import com.distribumind.shared.document.DocumentNumberService;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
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
    private static final String AR_CORRECTION = "SALES_AR_CORRECTION";
    private final BillingRepository billing;
    private final SalesBilling sales;
    private final CustomerService customers;
    private final DocumentNumberService numbers;
    private final AuditService audit;
    private final CurrentUserFacade user;
    private final WarehouseAccess access;
    private final IndependentApproval reviews;
    private final SettlementRepository settlements;
    private final InvoiceIssuerBrand invoiceBrand;
    private final ObjectMapper json;

    public BillingService(BillingRepository billing, SalesBilling sales, CustomerService customers,
                          DocumentNumberService numbers, AuditService audit, CurrentUserFacade user, WarehouseAccess access,
                          IndependentApproval reviews, SettlementRepository settlements,
                          InvoiceIssuerBrand invoiceBrand, ObjectMapper json) {
        this.billing = billing;
        this.sales = sales;
        this.customers = customers;
        this.numbers = numbers;
        this.audit = audit;
        this.user = user;
        this.access = access;
        this.reviews = reviews;
        this.settlements = settlements;
        this.invoiceBrand = invoiceBrand;
        this.json = json;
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
        Invoice invoice = visibleInvoice(id, scoped);
        return scoped ? new InvoiceDetail(invoice,billing.invoiceLines(invoice.id()),List.of()) : detail(invoice);
    }

    @Transactional(readOnly = true)
    public InvoiceDocument invoiceDocument(UUID id, boolean scoped) {
        Invoice invoice = visibleInvoice(id, scoped);
        String snapshot = billing.printableSnapshot(id)
                .orElseThrow(() -> new NotFoundException("Printable invoice is unavailable until issue"));
        try {
            return new InvoiceDocument(json.readTree(snapshot), invoice.effectiveStatus(),
                    new InvoiceSettlementSummary(invoice.allocated(), invoice.approvedCredits(),
                            invoice.outstanding(), LocalDate.now(ZoneId.of("Africa/Cairo"))));
        } catch (com.fasterxml.jackson.core.JsonProcessingException failure) {
            throw new IllegalStateException("Invoice snapshot is unreadable", failure);
        }
    }

    private Invoice visibleInvoice(UUID id, boolean scoped) {
        Invoice invoice = findInvoice(id, false);
        if (scoped && !actor().equals(customers.getForOrdering(invoice.customerId()).salesRepId())) {
            throw new NotFoundException("Invoice not found");
        }
        return invoice;
    }

    public InvoiceDetail createInvoice(InvoiceRequest request) {
        access.lockCommercialCapability("FINANCE");
        var order = sales.read(request.salesOrderId(), true);
        var selected = new HashSet<>(request.fulfilmentIds());
        var items = order.items().stream().filter(item -> selected.contains(item.fulfilmentId())).toList();
        if (items.stream().map(SalesBilling.BillableLine::fulfilmentId).distinct().count() != selected.size()) {
            throw new ConflictException("Every selected fulfilment must be posted against this sales order");
        }
        if (!selected.stream().allMatch(sales::delivered)) {
            throw new ConflictException("Invoice held until the selected shipments have verified delivery proof");
        }
        for (var item : items) {
            if (billing.fulfilmentAlreadyBilled(item.id())) {
                throw new ConflictException("This fulfilment is already on an active invoice");
            }
        }
        List<InvoiceLine> lines = items.stream().map(this::priceInvoiceLine).toList();
        BigDecimal total = lines.stream().map(InvoiceLine::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        LocalDate today = businessDate();
        int terms = order.termsDays() == null ? customers.getForOrdering(order.customerId()).paymentTermsDays() : order.termsDays();
        UUID id = UUID.randomUUID();
        billing.createInvoice(id, numbers.next("INVOICE", "INV", today), order.customerId(),
                request.salesOrderId(), today, today.plusDays(terms), total, lines);
        return detail(findInvoice(id, false));
    }

    public InvoiceDetail issue(UUID id) {
        access.lockCommercialCapability("FINANCE");
        var customer = customers.lockForOrdering(findInvoice(id, false).customerId());
        var invoice = findInvoice(id, true);
        if (List.of("UNPAID", "PARTIALLY_PAID", "PAID", "OVERDUE").contains(invoice.status())) return detail(invoice);
        if (!"DRAFT".equals(invoice.status())) throw new ConflictException("Only a draft invoice can be issued");
        applyInvoicedQuantity(invoice, false);
        LocalDate today = businessDate();
        Integer capturedTerms = sales.read(invoice.salesOrderId(), false).termsDays();
        int terms = capturedTerms == null ? customer.paymentTermsDays() : capturedTerms;
        billing.issue(id, today, today.plusDays(terms), invoice.total().signum() == 0 ? "PAID" : "UNPAID");
        billing.capturePrintableSnapshot(id, json.valueToTree(invoiceBrand.identity()).toString(), terms);
        if (invoice.total().signum() > 0) {
            billing.prepaidForOrder(invoice.salesOrderId()).ifPresent(prepaid -> {
                if (prepaid.remaining().compareTo(invoice.total()) < 0) {
                    throw new ConflictException("Committed prepaid funds no longer cover the delivered invoice");
                }
                settlements.post(UUID.randomUUID(), id, prepaid.paymentId(), null, invoice.total(),
                        actor(), null, invoice.salesOrderId());
                billing.refreshSettlement(id);
            });
        }
        record("INVOICE_ISSUED", "INVOICE", id, "Invoice " + invoice.number() + " issued");
        return detail(findInvoice(id, false));
    }

    public InvoiceDetail voidInvoice(UUID id, String reason) {
        access.lockCommercialCapability("FINANCE");
        customers.lockForOrdering(findInvoice(id, false).customerId());
        var invoice = findInvoice(id, true);
        if ("VOID".equals(invoice.status())) return detail(invoice);
        if (!"DRAFT".equals(invoice.status())) throw new ConflictException("Request independent Finance correction for a posted invoice");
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
        access.lockCommercialCapability("FINANCE");
        customers.lockForOrdering(request.customerId());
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
        if (allocated.compareTo(request.amount()) > 0) {
            throw new ConflictException("Allocations exceed the recorded payment amount");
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
        record("PAYMENT_RECORDED", "PAYMENT", key, "Payment " + number + " recorded");
        return payment(key);
    }

    public Settlement applyPayment(UUID key, UUID paymentId, Allocation allocation) {
        access.lockCommercialCapability("FINANCE");
        var payment = payment(paymentId);
        customers.lockForOrdering(payment.customerId());
        var invoice = findInvoice(allocation.invoiceId(), true);
        requireSameCustomer(payment.customerId(), invoice);
        var replay = findSettlementReplay(key, paymentId, null, allocation);
        if (replay != null) return replay;
        billing.requireAvailable(paymentId, payment.customerId(), allocation.amount());
        return applyValue(key, invoice, paymentId, null, allocation.amount());
    }

    public Settlement applyCredit(UUID key, UUID creditId, Allocation allocation) {
        access.lockCommercialCapability("FINANCE");
        var credit = settlements.credit(creditId).orElseThrow(() -> new NotFoundException("Customer credit not found"));
        customers.lockForOrdering(credit.customerId());
        var invoice = findInvoice(allocation.invoiceId(), true);
        requireSameCustomer(credit.customerId(), invoice);
        var replay = findSettlementReplay(key, null, creditId, allocation);
        if (replay != null) return replay;
        var current = settlements.credit(creditId).orElseThrow();
        if (allocation.amount().compareTo(current.remaining()) > 0) throw new ConflictException("Allocation exceeds remaining customer credit");
        return applyValue(key, invoice, null, creditId, allocation.amount());
    }

    @Transactional(readOnly = true)
    public List<CustomerCredit> customerCredits(UUID customerId) {
        return settlements.credits(customerId);
    }

    @Transactional(readOnly = true)
    public List<Correction> corrections(UUID invoiceId) {
        return settlements.corrections(invoiceId);
    }

    public Correction requestCorrection(UUID key, UUID invoiceId, CorrectionRequest request) {
        access.lockCommercialCapability("FINANCE");
        customers.lockForOrdering(findInvoice(invoiceId, false).customerId());
        var invoice = findInvoice(invoiceId, true);
        var prior = settlements.correction(key);
        if (prior.isPresent()) {
            var correction = prior.get();
            if (!correction.invoiceId().equals(invoiceId)
                    || !java.util.Objects.equals(correction.paymentAllocationId(), request.paymentAllocationId())
                    || !correction.reason().equals(request.reason().strip()) || !reviews.requester(AR_CORRECTION, key).equals(actor())) {
                throw new ConflictException("This key was used for different correction evidence");
            }
            return correction;
        }
        requireCorrectionEligible(invoice, request.paymentAllocationId());
        var proposal = new Correction(key, invoice.customerId(), invoiceId, request.paymentAllocationId(),
                billing.version(invoiceId), request.reason().strip(), false);
        settlements.propose(proposal);
        reviews.request(AR_CORRECTION, key, "FINANCE", null, correctionMaterial(proposal));
        record("AR_CORRECTION_REQUESTED", "INVOICE", invoiceId, request.reason().strip());
        return proposal;
    }

    public Correction approveCorrection(UUID invoiceId, UUID key) {
        access.lockCommercialCapability("FINANCE");
        customers.lockForOrdering(findInvoice(invoiceId, false).customerId());
        var invoice = findInvoice(invoiceId, true);
        var proposal = settlements.correction(key).filter(row -> row.invoiceId().equals(invoiceId))
                .orElseThrow(() -> new NotFoundException("Financial correction not found"));
        if (reviews.requester(AR_CORRECTION, key).equals(actor())) throw new ConflictException("Independent Finance review is required");
        if (proposal.applied()) return proposal;
        if (billing.version(invoiceId) != proposal.observedVersion()) throw new ConflictException("Invoice changed after correction request");
        requireCorrectionEligible(invoice, proposal.paymentAllocationId());
        reviews.approve(AR_CORRECTION, key, "FINANCE", correctionMaterial(proposal));
        if (proposal.paymentAllocationId() == null) {
            applyInvoicedQuantity(invoice, true);
            billing.voidInvoice(invoiceId);
        } else {
            var original = settlements.reversible(proposal.paymentAllocationId(), invoiceId).orElseThrow();
            settlements.post(key, invoiceId, original.paymentId(), null, original.amount().negate(), actor(), original.id(), null);
            billing.refreshSettlement(invoiceId);
        }
        settlements.markCorrected(key);
        record("AR_CORRECTION_APPLIED", "INVOICE", invoiceId, proposal.reason());
        return settlements.correction(key).orElseThrow();
    }

    private void requireCorrectionEligible(Invoice invoice, UUID allocationId) {
        if (List.of("DRAFT", "VOID").contains(invoice.status())) throw new ConflictException("A posted invoice is required");
        if (allocationId != null) {
            if (settlements.reversible(allocationId, invoice.id()).isEmpty()) {
                throw new ConflictException("Choose an eligible, unreversed payment settlement");
            }
        } else if (invoice.allocated().signum() != 0 || invoice.approvedCredits().signum() != 0 || billing.hasReturnClaims(invoice.id())) {
            throw new ConflictException("The invoice has settlement or return activity requiring reconciliation");
        }
    }

    private List<Object> correctionMaterial(Correction proposal) {
        return List.of(proposal.invoiceId(), proposal.customerId(), proposal.observedVersion(),
                java.util.Objects.toString(proposal.paymentAllocationId(), ""), proposal.reason());
    }

    private Settlement findSettlementReplay(UUID key, UUID payment, UUID credit, Allocation requested) {
        return settlements.find(key).map(prior -> {
            if (!java.util.Objects.equals(payment, prior.paymentId()) || !java.util.Objects.equals(credit, prior.creditNoteId())
                    || !requested.invoiceId().equals(prior.invoiceId()) || requested.amount().compareTo(prior.amount()) != 0
                    || prior.prepaidOrderId() != null) {
                throw new ConflictException("This key was used for a different settlement");
            }
            return prior;
        }).orElse(null);
    }

    private Settlement applyValue(UUID key, Invoice invoice, UUID payment, UUID credit, BigDecimal amount) {
        if (amount.signum() <= 0 || amount.compareTo(invoice.outstanding()) > 0) {
            throw new ConflictException("Allocation exceeds the eligible outstanding balance");
        }
        var posted = settlements.post(key, invoice.id(), payment, credit, amount, actor(), null, null);
        billing.refreshSettlement(invoice.id());
        record("AR_SETTLEMENT_POSTED", "INVOICE", invoice.id(), amount.toPlainString());
        return posted;
    }

    private void requireSameCustomer(UUID customer, Invoice invoice) {
        if (!customer.equals(invoice.customerId())) throw new ConflictException("Invoice belongs to a different customer");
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
        access.lockCommercialCapability("FINANCE");
        customers.lockForOrdering(findInvoice(invoiceId, false).customerId());
        var invoice = findInvoice(invoiceId, true);
        String number = numbers.next("CREDIT_NOTE", "CN", businessDate());
        UUID note = billing.createCreditNote(number, invoiceId, returnId, amount);
        settlements.manageCredit(note);
        BigDecimal applied = amount.min(invoice.outstanding());
        if (applied.signum() > 0) settlements.post(UUID.randomUUID(), invoiceId, null, note, applied, actor(), null, null);
        billing.refreshSettlement(invoiceId);
        record("CREDIT_NOTE_APPROVED", "INVOICE", invoiceId, "Credit note " + number + " approved");
    }

    private Payment requireSamePayment(Payment prior, PaymentRequest request) {
        var amounts = request.allocations().stream().collect(Collectors.groupingBy(Allocation::invoiceId));
        var initial = billing.initialAllocations(prior.id());
        boolean matches = prior.customerId().equals(request.customerId())
                && prior.paymentDate().equals(request.paymentDate())
                && prior.amount().compareTo(request.amount()) == 0
                && prior.method().equals(request.method().name())
                && java.util.Objects.equals(prior.reference(), request.reference() == null ? null : request.reference().strip())
                && initial.size() == request.allocations().size()
                && initial.stream().allMatch(allocation -> {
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
            if (!reversing && !sales.delivered(source.fulfilmentId())) {
                throw new ConflictException("Invoice held until the shipment has verified delivery proof");
            }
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
