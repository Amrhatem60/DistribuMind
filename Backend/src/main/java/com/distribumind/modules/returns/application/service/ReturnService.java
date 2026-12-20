package com.distribumind.modules.returns.application.service;
import com.distribumind.modules.inventory.api.RetryInventoryTransaction;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;

import static com.distribumind.modules.returns.presentation.dto.ReturnDtos.*;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.finance.api.ReturnBilling;
import com.distribumind.modules.inventory.api.InventoryFacade;
import com.distribumind.modules.returns.infrastructure.persistence.ReturnRepository;
import com.distribumind.modules.sales.api.SalesBilling;
import com.distribumind.modules.warehouses.application.service.WarehouseService;
import com.distribumind.shared.document.DocumentNumberService;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReturnService {
    private final WarehouseAccess access;
    private final com.distribumind.shared.approval.IndependentApproval reviews;
    private final ReturnRepository returns;
    private final ReturnBilling billing;
    private final SalesBilling sales;
    private final InventoryFacade inventory;
    private final WarehouseService warehouses;
    private final CustomerService customers;
    private final DocumentNumberService numbers;
    private final CurrentUserFacade user;
    private final AuditService audit;

    public ReturnService(com.distribumind.shared.approval.IndependentApproval reviews,WarehouseAccess access, ReturnRepository returns, ReturnBilling billing, SalesBilling sales, InventoryFacade inventory,
                         WarehouseService warehouses, CustomerService customers, DocumentNumberService numbers,
                         CurrentUserFacade user, AuditService audit) {
        this.access = access; this.reviews=reviews;
        this.returns = returns;
        this.billing = billing;
        this.sales = sales;
        this.inventory = inventory;
        this.warehouses = warehouses;
        this.customers = customers;
        this.numbers = numbers;
        this.user = user;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<ReturnRecord> list(boolean scoped) {
        return returns.visible(actor(),enterprise(),access.hasRole("SALES_REP"),access.hasRole("WAREHOUSE"));
    }

    @Transactional(readOnly = true)
    public ReturnRecord get(UUID id, boolean scoped) {
        var record = find(id, false);
        var sites = returns.returnSites(id);
        if (!enterprise() && !(access.hasRole("WAREHOUSE") && !sites.isEmpty() && access.assignedSites().containsAll(sites))
                && !(access.hasRole("SALES_REP") && actor().equals(customers.getForOrdering(record.customerId()).salesRepId()))) {
            throw new NotFoundException("Return not found");
        }
        return record;
    }

    @Transactional(readOnly = true)
    public List<ReturnBilling.InvoiceReference> eligibleInvoices(int page, int size) {
        return billing.issuedSales(actor(),page,size);
    }

    @Transactional(readOnly = true)
    public List<EligibleLine> eligibleLines(UUID invoiceId) {
        var sites = returns.invoiceSites(invoiceId);
        if (sites.isEmpty() || (!access.hasRole("SUPER_ADMIN") && !access.assignedSites().containsAll(sites))) throw WarehouseAccess.missing();
        var invoice = billing.issuedSale(invoiceId);
        var posted = sales.read(invoice.orderId(), false).items().stream()
                .collect(Collectors.toMap(SalesBilling.BillableLine::id, Function.identity()));
        return invoice.lines().stream().filter(line -> posted.containsKey(line.fulfilmentItemId())
                        && sales.delivered(posted.get(line.fulfilmentItemId()).fulfilmentId()))
                .map(line -> new EligibleLine(line.fulfilmentItemId(), posted.get(line.fulfilmentItemId()).productId(),
                        line.quantity().subtract(returns.used(invoiceId, line.fulfilmentItemId(), false))))
                .filter(line -> line.remaining().signum() > 0).toList();
    }

    public ReturnRecord create(Request request) {
        requireSites(returns.invoiceSites(request.invoiceId()));
        customers.lockForOrdering(billing.issuedSale(request.invoiceId()).customerId());
        var invoice = billing.lockIssuedSale(request.invoiceId());
        var posted = sales.read(invoice.orderId(), false).items().stream()
                .collect(Collectors.toMap(SalesBilling.BillableLine::id, Function.identity()));
        var invoiced = invoice.lines().stream().collect(Collectors.toMap(ReturnBilling.InvoicedLine::fulfilmentItemId, Function.identity()));
        UUID id = UUID.randomUUID();
        String number = numbers.next("RETURN", "RET", LocalDate.now(ZoneId.of("Africa/Cairo")));
        returns.create(id, number, invoice.customerId(), invoice.orderId(), request.invoiceId(), request.reason().strip(),actor());
        var distinct = new HashSet<UUID>();
        for (RequestLine item : request.items()) {
            var source = posted.get(item.fulfilmentItemId());
            var billed = invoiced.get(item.fulfilmentItemId());
            if (!distinct.add(item.fulfilmentItemId()) || source == null || billed == null || !sales.delivered(source.fulfilmentId())) {
                throw new ConflictException("Select distinct invoice lines with verified shipment delivery");
            }
            var used = returns.used(request.invoiceId(), item.fulfilmentItemId(), false);
            if (used.add(item.quantity()).compareTo(billed.quantity()) > 0) {
                throw new ConflictException("Return quantity exceeds the invoice quantity available for return");
            }
            returns.addItem(id, item.fulfilmentItemId(), source.productId(), source.orderItemId(), item.quantity());
        }
        record(id, "RETURN_REQUESTED", "Requested return " + number);
        return find(id, false);
    }

    public ReturnRecord inspect(UUID id, Inspection inspection) {
        requireSites(returns.returnSites(id));
        var result = requireStatus(id, "REQUESTED");
        var decisions = new HashMap<UUID, InspectionLine>();
        for (var item : inspection.items()) {
            if (decisions.putIfAbsent(item.returnItemId(), item) != null) throw new ConflictException("Inspect each line once");
        }
        if (decisions.size() != result.items().size()) throw new ConflictException("Inspect every return line");
        for (ReturnLine line : result.items()) {
            var decision = decisions.get(line.id());
            if (decision == null) throw new ConflictException("Inspection contains an item from a different return");
            if (decision.disposition() == Disposition.RESTOCKABLE) {
                if (decision.warehouseId() == null) throw new ConflictException("Choose a restock warehouse");
                access.requireOperation(decision.warehouseId(),"WAREHOUSE");
                warehouses.requireActive(decision.warehouseId());
            } else if (decision.warehouseId() != null) {
                throw new ConflictException("Only restockable items can have a restock warehouse");
            }
            returns.inspect(line.id(), decision);
        }
        boolean rejected = decisions.values().stream().allMatch(item -> item.disposition() == Disposition.REJECTED);
        returns.recordInspector(id, actor());
        return advance(id, rejected ? "REJECTED" : "INSPECTED");
    }

    public ReturnRecord approve(UUID id) {
        access.lockCommercialCapability("FINANCE");
        customers.lockForOrdering(find(id, false).customerId());
        var result = find(id, true);
        UUID requester = returns.requester(id);
        UUID inspector = returns.inspector(id);
        if (requester == null || inspector == null || requester.equals(actor()) || inspector.equals(actor())
                || reviews.requester("RETURN_CREDIT", id).equals(actor())) {
            throw new ConflictException("Credit requires independent Finance review after warehouse receipt");
        }
        if ("CREDITED".equals(result.status())) return result;
        if (!"RECEIVED".equals(result.status())) throw new ConflictException("Receive inspected stock before issuing a credit");
        reviews.approve("RETURN_CREDIT",id,"FINANCE",result.items());
        var invoice = billing.lockIssuedSale(result.invoiceId());
        Map<UUID, ReturnBilling.InvoicedLine> invoiced = invoice.lines().stream()
                .collect(Collectors.toMap(ReturnBilling.InvoicedLine::fulfilmentItemId, Function.identity()));
        BigDecimal credit = BigDecimal.ZERO;
        for (ReturnLine item : accepted(result)) {
            var source = invoiced.get(item.fulfilmentItemId());
            if (source == null) throw new ConflictException("Return line no longer has an issued invoice source");
            BigDecimal alreadyApproved = returns.used(result.invoiceId(), item.fulfilmentItemId(), true);
            BigDecimal next = alreadyApproved.add(item.quantity());
            if (next.compareTo(source.quantity()) > 0) throw new ConflictException("Return exceeds invoiced quantity");
            credit = credit.add(prorate(source, next).subtract(prorate(source, alreadyApproved)));
        }
        if (credit.signum() > 0) billing.creditReturn(result.invoiceId(), id, credit);
        return advance(id, "CREDITED");
    }
    @RetryInventoryTransaction
    public ReturnRecord receive(UUID id) {
        requireSites(returns.returnSites(id));
        var result = find(id, true);
        if (returns.inspector(id) == null) throw new ConflictException("Hold historical return until inspection evidence is reconciled");
        var sourceSites = returns.invoiceSites(result.invoiceId());
        if (sourceSites.size() != 1) throw new ConflictException("Reconcile the original shipment's warehouse before receipt");
        for (var line : accepted(result)) {
            if (Disposition.RESTOCKABLE.name().equals(line.disposition())) access.requireOperation(line.warehouseId(), "WAREHOUSE");
        }
        if (List.of("RECEIVED", "CREDITED").contains(result.status())) return result;
        if (!"INSPECTED".equals(result.status())) throw new ConflictException("Only inspected stock can be received");
        var posted = sales.read(result.orderId(), true).items().stream()
                .collect(Collectors.toMap(SalesBilling.BillableLine::id, Function.identity()));
        var restockLines = accepted(result).stream()
                .filter(item -> Disposition.RESTOCKABLE.name().equals(item.disposition()))
                .map(item -> new InventoryFacade.StockKey(item.warehouseId(), item.productId())).toList();
        sales.lockItems(result.orderId());
        inventory.lockStock(restockLines);
        for (ReturnLine item : accepted(result)) {
            var source = posted.get(item.fulfilmentItemId());
            if (source == null || !sales.delivered(source.fulfilmentId())) {
                throw new ConflictException("Return line has no verified delivered shipment source");
            }
            BigDecimal previous = returns.receivedQuantity(item.fulfilmentItemId());
            BigDecimal original = returnValue(source, previous, item.quantity());
            UUID destination = sourceSites.get(0);
            if (Disposition.RESTOCKABLE.name().equals(item.disposition())) {
                if (original == null) throw new ConflictException("Hold sellable return until original inventory cost is reconciled");
                destination = item.warehouseId();
                inventory.restockReturn(id, item.id(), item.productId(), destination, item.quantity(), original);
            }
            returns.custody(item, destination, original, actor());
            sales.markReturned(item.orderItemId(), item.quantity());
        }
        var received = advance(id, "RECEIVED");
        reviews.request("RETURN_CREDIT", id, "WAREHOUSE", access.assignmentId(sourceSites.get(0), false), received.items());
        return received;
    }

    private BigDecimal returnValue(SalesBilling.BillableLine source, BigDecimal previous, BigDecimal quantity) {
        if (source.capturedValue() == null) {
            return source.unitCost() == null ? null : source.unitCost().multiply(quantity);
        }
        BigDecimal next = previous.add(quantity);
        if (next.compareTo(source.quantity()) > 0) {
            throw new ConflictException("Returned quantity exceeds the captured fulfilment quantity");
        }
        return source.capturedValue().multiply(next).divide(source.quantity(), 6, RoundingMode.HALF_UP)
                .subtract(source.capturedValue().multiply(previous).divide(source.quantity(), 6, RoundingMode.HALF_UP));
    }

    private List<ReturnLine> accepted(ReturnRecord result) {
        return result.items().stream().filter(item -> !"REJECTED".equals(item.disposition())).toList();
    }

    private BigDecimal prorate(ReturnBilling.InvoicedLine source, BigDecimal quantity) {
        return source.net().multiply(quantity).divide(source.quantity(), 2, RoundingMode.HALF_UP);
    }

    private ReturnRecord requireStatus(UUID id, String expected) {
        var result = find(id, true);
        if (!expected.equals(result.status())) throw new ConflictException("Return must be in " + expected + " status");
        return result;
    }

    private ReturnRecord find(UUID id, boolean lock) {
        return returns.find(id, lock).orElseThrow(() -> new NotFoundException("Return not found"));
    }

    private ReturnRecord advance(UUID id, String state) {
        returns.status(id, state);
        record(id, "RETURN_" + state, "Return changed to " + state);
        return find(id, false);
    }

    private boolean enterprise() { return access.financialOversight(); }
    private void requireSites(List<UUID> sites) {
        if (sites.isEmpty()) throw WarehouseAccess.missing();
        for (UUID site : sites) access.requireOperation(site,"WAREHOUSE");
    }

    private UUID actor() { return user.currentUserId().orElseThrow(); }

    private void record(UUID id, String action, String summary) {
        audit.record(actor(), action, "RETURN", id.toString(), summary);
    }
}
