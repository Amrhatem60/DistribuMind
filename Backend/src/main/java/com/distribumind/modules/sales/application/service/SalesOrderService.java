package com.distribumind.modules.sales.application.service;
import com.distribumind.modules.inventory.api.RetryInventoryTransaction;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;

import static com.distribumind.modules.sales.presentation.dto.SalesOrderDtos.*;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.catalog.application.service.CatalogService;
import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.customers.presentation.dto.CustomerDtos.CustomerResponse;
import com.distribumind.modules.finance.application.service.CreditExposureService;
import com.distribumind.modules.finance.api.PrepaidFunds;
import com.distribumind.modules.inventory.application.service.InventoryService;
import com.distribumind.modules.pricing.application.service.PricingService;
import com.distribumind.modules.sales.infrastructure.persistence.SalesOrderRepository;
import com.distribumind.modules.sales.infrastructure.persistence.SalesCommercialRepository;
import com.distribumind.modules.sales.infrastructure.persistence.ShipmentRepository;
import com.distribumind.modules.warehouses.application.service.WarehouseService;
import com.distribumind.shared.document.DocumentNumberService;
import com.distribumind.shared.approval.IndependentApproval;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.shared.settings.SystemSettingsService;
import java.math.BigDecimal;
import com.distribumind.modules.inventory.api.InventoryFacade.StockKey;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SalesOrderService {
    private static final String CREDIT_EXCEPTION = "SALES_CREDIT_EXCEPTION";
    private final WarehouseAccess access;
    private final SalesOrderRepository orders;
    private final CatalogService catalog;
    private final CustomerService customers;
    private final WarehouseService warehouses;
    private final PricingService pricing;
    private final CreditExposureService credit;
    private final InventoryService inventory;
    private final SalesOrderReservationService reservations;
    private final SystemSettingsService settings;
    private final DocumentNumberService numbers;
    private final CurrentUserFacade user;
    private final AuditService audit;
    private final SalesCommercialRepository commercial;
    private final IndependentApproval reviews;
    private final PrepaidFunds funds;
    private final ShipmentRepository shipments;

    public SalesOrderService(WarehouseAccess access, SalesOrderRepository orders, CatalogService catalog, CustomerService customers,
                             WarehouseService warehouses, PricingService pricing, CreditExposureService credit,
                             InventoryService inventory, SalesOrderReservationService reservations,
                             SystemSettingsService settings, DocumentNumberService numbers, CurrentUserFacade user,
                             AuditService audit, SalesCommercialRepository commercial, IndependentApproval reviews,
                             PrepaidFunds funds, ShipmentRepository shipments) {
        this.access = access;
        this.orders = orders;
        this.catalog = catalog;
        this.customers = customers;
        this.warehouses = warehouses;
        this.pricing = pricing;
        this.credit = credit;
        this.inventory = inventory;
        this.reservations = reservations;
        this.settings = settings;
        this.numbers = numbers;
        this.user = user;
        this.audit = audit;
        this.commercial = commercial;
        this.reviews = reviews;
        this.funds = funds;
        this.shipments = shipments;
    }

    @Transactional(readOnly = true)
    public List<OrderSummary> list(boolean scoped, int page, int size, boolean fulfilmentQueue) {
        return orders.visibleOrders(actor(),enterpriseRead(),access.hasRole("SALES_REP"),siteRead(),page,size,fulfilmentQueue);
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('MANAGER','SALES_REP','WAREHOUSE','FINANCE','SUPER_ADMIN')")
    public long dashboardOpenCount(UUID site) {
        return orders.openCount(actor(), enterpriseRead(), access.hasRole("SALES_REP"), siteRead(), site);
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('MANAGER','SALES_REP','WAREHOUSE','FINANCE','SUPER_ADMIN')")
    public List<SalesOrderRepository.Commitment> dashboardCommitments(UUID site) {
        return orders.openCommitments(actor(), enterpriseRead(), access.hasRole("SALES_REP"), siteRead(), site);
    }

    @Transactional(readOnly = true)
    public OrderDetail get(UUID id, boolean scoped) {
        OrderSummary order = find(id, false);
        if (!enterpriseRead() && !(siteRead() && access.assignedSites().contains(order.warehouseId()))
                && !(access.hasRole("SALES_REP") && actor().equals(customers.getForOrdering(order.customerId()).salesRepId()))) {
            throw WarehouseAccess.missing();
        }
        return detail(order);
    }

    public OrderDetail saveDraft(UUID id, DraftRequest request, boolean scoped) {
        access.lockCommercialCapability(scoped ? "SALES_REP" : "MANAGER");
        CustomerResponse customer = customers.lockForOrdering(request.customerId());
        OrderSummary existing = id == null ? null : find(id, true);
        if (existing != null) {
            requireScope(customers.getForOrdering(existing.customerId()), scoped);
            requireStatus(existing, "DRAFT");
        }
        requireScope(customer, scoped);
        requireActive(customer);
        access.requireCommercialSite(request.warehouseId());
        warehouses.requireActive(request.warehouseId());
        if (request.requiredDate() != null && request.requiredDate().isBefore(request.orderDate())) {
            throw new ConflictException("Required date cannot precede the order date");
        }

        List<OrderLine> lines = priceLines(request, existing);
        BigDecimal total = sum(lines.stream().map(OrderLine::lineTotal).toList());
        BigDecimal discounts = sum(lines.stream().map(OrderLine::discount).toList());
        UUID orderId = existing == null ? UUID.randomUUID() : existing.id();
        OrderSummary order = new OrderSummary(orderId, existing == null
                ? numbers.next("SALES_ORDER", "SO", request.orderDate()) : existing.orderNumber(),
                customer.id(), request.warehouseId(), request.orderDate(), request.requiredDate(),
                request.paymentType(), "DRAFT", total.add(discounts), discounts, total,
                existing == null ? 0 : existing.version() + 1);
        if (existing == null) orders.create(order, customer.salesRepId());
        else orders.updateDraft(order, customer.salesRepId());
        orders.replaceItems(orderId, lines);
        return detail(order);
    }
    @RetryInventoryTransaction
    public OrderDetail confirm(UUID id, Confirmation confirmation, boolean manager) {
        access.lockCommercialCapability(manager ? "MANAGER" : "SALES_REP");
        CustomerResponse customer = lockCustomer(id);
        OrderSummary order = lockOrder(id, customer.id());
        requireScope(customer, !manager);
        requireActive(customer);
        access.requireCommercialSite(order.warehouseId());
        warehouses.requireActive(order.warehouseId());
        if (confirmation.commandId() != null) {
            var prior = commercial.command(confirmation.commandId());
            if (prior.isPresent()) {
                var accepted = prior.get();
                if (!accepted.orderId().equals(id) || !Objects.equals(accepted.paymentId(), confirmation.paymentId())
                        || !Objects.equals(accepted.creditExceptionId(), confirmation.creditExceptionId())
                        || !Objects.equals(accepted.expectedVersion(), confirmation.expectedVersion())) {
                    throw new ConflictException("This command was used for a different confirmation");
                }
                return detail(order);
            }
        }
        requireStatus(order, "DRAFT");
        if (confirmation.expectedVersion() != null && order.version() != confirmation.expectedVersion()) {
            throw new ConflictException("The sales order changed; refresh before confirming");
        }
        if (!settings.reservationEnabled()) {
            throw new ConflictException("Order confirmation requires inventory reservations to be enabled");
        }
        List<OrderLine> lines = orders.items(id);
        if (lines.isEmpty()) throw new ConflictException("The order has no items");
        validateDiscounts(lines);
        BigDecimal prepaid = authorizeTerms(order, confirmation);
        reservations.lockPools(id, lines.stream().map(line -> new StockKey(order.warehouseId(), line.productId())).toList());
        for (OrderLine line : lines) {
            catalog.requireOrderQuantity(line.productId(), line.quantity());
            if (!reservations.reserveOrderItem(id, line.id(), line.quantity())) {
                throw new ConflictException("Insufficient available stock for order item " + line.productId());
            }
        }
        commercial.recordCommitment(order, customer.paymentTermsDays(), confirmation, prepaid);
        orders.transition(id, "CONFIRMED");
        record(id, "SALES_ORDER_CONFIRMED", "Sales order " + order.orderNumber() + " confirmed");
        return detail(find(id, false));
    }
    @RetryInventoryTransaction
    public OrderDetail cancel(UUID id, String reason, boolean scoped) {
        access.lockCommercialCapability(scoped ? "SALES_REP" : "MANAGER");
        CustomerResponse customer = lockCustomer(id);
        OrderSummary order = lockOrder(id, customer.id());
        requireScope(customer, scoped);
        if (!List.of("DRAFT", "CONFIRMED").contains(order.status())) {
            throw new ConflictException("Only draft and unfulfilled confirmed orders can be cancelled");
        }
        requireNoStagedShipments(id);
        List<OrderLine> lines = orders.items(id);
        if (lines.stream().anyMatch(line -> line.reservedQty().signum() > 0)) {
            reservations.lockPools(id, lines.stream().filter(line -> line.reservedQty().signum() > 0)
                    .map(line -> new StockKey(order.warehouseId(), line.productId())).toList());
        }
        for (OrderLine line : lines) {
            if (line.fulfilledQty().signum() != 0) throw new ConflictException("The order already has fulfilled stock");
            if (line.reservedQty().signum() > 0) reservations.releaseOrderItem(id, line.id(), line.reservedQty());
        }
        orders.transition(id, "CANCELLED");
        record(id, "SALES_ORDER_CANCELLED", reason.strip());
        return detail(find(id, false));
    }

    @RetryInventoryTransaction
    public OrderDetail closeRemainder(UUID id, String reason, boolean scoped) {
        access.lockCommercialCapability(scoped ? "SALES_REP" : "MANAGER");
        CustomerResponse customer = lockCustomer(id);
        var order = lockOrder(id, customer.id());
        requireScope(customer, scoped);
        access.requireCommercialSite(order.warehouseId());
        if (commercial.terms(id).isEmpty()) throw new ConflictException("Reconcile historical reservation and shipment evidence first");
        if (!"PARTIALLY_FULFILLED".equals(order.status()) || reason == null || reason.isBlank()) {
            throw new ConflictException("Only a partially fulfilled order with a documented reason can be short closed");
        }
        requireNoStagedShipments(id);
        var lines = orders.items(id);
        reservations.lockPools(id, lines.stream().filter(line -> line.reservedQty().signum() > 0)
                .map(line -> new StockKey(order.warehouseId(), line.productId())).toList());
        BigDecimal cancelled = BigDecimal.ZERO;
        for (var line : lines) {
            if (line.reservedQty().signum() > 0) reservations.releaseOrderItem(id, line.id(), line.reservedQty());
            var fulfilledNet = line.lineTotal().multiply(line.fulfilledQty()).divide(line.quantity(), 2, RoundingMode.HALF_UP);
            cancelled = cancelled.add(line.lineTotal().subtract(fulfilledNet));
        }
        shipments.closeRemainder(id, actor(), cancelled, reason.strip());
        orders.transition(id, "SHORT_CLOSED");
        record(id, "SALES_ORDER_SHORT_CLOSED", reason.strip());
        return detail(find(id, false));
    }

    private void requireNoStagedShipments(UUID id) {
        if (shipments.orderShipments(id).stream().anyMatch(shipment -> List.of("PICKED", "PACKED").contains(shipment.status()))) {
            throw new ConflictException("Cancel unshipped warehouse work before releasing its reservation");
        }
    }

    private List<OrderLine> priceLines(DraftRequest draft, OrderSummary existing) {
        List<OrderLine> result = new ArrayList<>(draft.items().size());
        List<OrderLine> previous = existing == null ? List.of() : orders.items(existing.id());
        var products = new HashSet<UUID>();
        for (LineRequest line : draft.items()) {
            if (!products.add(line.productId())) throw new ConflictException("A product can appear only once in an order");
            catalog.requireOrderQuantity(line.productId(), line.quantity());
            OrderLine unchanged = previous.stream().filter(old -> old.productId().equals(line.productId())
                    && old.quantity().compareTo(line.quantity()) == 0).findFirst().orElse(null);
            boolean samePriceInputs = unchanged != null && existing.customerId().equals(draft.customerId())
                    && existing.orderDate().equals(draft.orderDate());
            var quote = samePriceInputs ? null
                    : pricing.quote(draft.customerId(), line.productId(), line.quantity(), draft.orderDate(), false);
            if (quote != null && !"EGP".equals(quote.currency())) {
                throw new ConflictException("Sales orders require a price in EGP");
            }
            BigDecimal unitPrice = samePriceInputs ? unchanged.unitPrice() : quote.unitPrice();
            UUID sourceList = samePriceInputs ? unchanged.priceListId() : quote.priceListId();
            BigDecimal gross = unitPrice.multiply(line.quantity()).setScale(2, RoundingMode.HALF_UP);
            BigDecimal discount = line.discount() == null ? BigDecimal.ZERO : line.discount();
            if (discount.compareTo(gross) > 0) throw new ConflictException("Line discount exceeds the gross price");
            result.add(new OrderLine(UUID.randomUUID(), line.productId(), sourceList, line.quantity(), unitPrice,
                    discount, gross.subtract(discount), BigDecimal.ZERO, BigDecimal.ZERO));
        }
        return result;
    }

    public CreditException requestCreditException(UUID id, String reason, boolean manager) {
        String role = manager ? "MANAGER" : "SALES_REP";
        access.lockCommercialCapability(role);
        CustomerResponse customer = lockCustomer(id);
        OrderSummary order = lockOrder(id, customer.id());
        requireScope(customer, !manager);
        requireActive(customer);
        requireStatus(order, "DRAFT");
        access.requireCommercialSite(order.warehouseId());
        if (order.paymentType() != PaymentType.CREDIT || reason == null || reason.isBlank()) {
            throw new ConflictException("Provide a reason for a credit order exception");
        }
        var exposure = credit.get(order.customerId(), false);
        BigDecimal projected = exposure.exposure().add(order.totalAmount());
        BigDecimal excess = projected.subtract(exposure.creditLimit());
        if (excess.signum() <= 0) throw new ConflictException("The order does not require additional credit");
        var request = commercial.propose(order, projected, excess, reason.strip());
        reviews.request(CREDIT_EXCEPTION, request.id(), role, null, creditMaterial(request));
        record(id, "SALES_CREDIT_EXCEPTION_REQUESTED", request.id().toString());
        return request;
    }

    public CreditException approveCreditException(UUID id, UUID requestId) {
        access.lockCommercialCapability("FINANCE");
        CustomerResponse customer = lockCustomer(id);
        OrderSummary order = lockOrder(id, customer.id());
        requireActive(customer);
        access.requireCommercialSite(order.warehouseId());
        requireStatus(order, "DRAFT");
        var request = commercial.currentRequest(id, requestId);
        checkCreditMaterial(order, request);
        reviews.approve(CREDIT_EXCEPTION, request.id(), "FINANCE", creditMaterial(request));
        record(id, "SALES_CREDIT_EXCEPTION_APPROVED", request.id().toString());
        return request;
    }

    @Transactional(readOnly = true)
    public List<CreditExceptionView> creditExceptions(UUID id) {
        var order = get(id, true).order();
        return "DRAFT".equals(order.status()) ? commercial.activeRequests(order) : List.of();
    }

    @Transactional(readOnly = true)
    public List<PrepaidFunds.AvailablePayment> availablePayments(UUID id, boolean manager) {
        OrderSummary order = find(id, false);
        requireScope(customers.getForOrdering(order.customerId()), !manager);
        requireStatus(order, "DRAFT");
        return order.paymentType() == PaymentType.CASH ? funds.availableFor(order.customerId()) : List.of();
    }

    private List<Object> creditMaterial(CreditException request) {
        return List.of(request.orderId(), request.customerId(), request.orderVersion(), request.commercialAmount(),
                request.projectedExposure(), request.excess(), request.reason(), request.expiresAt().toInstant().toString());
    }

    private void validateDiscounts(List<OrderLine> lines) {
        BigDecimal maximum = settings.maxDiscountPercentage();
        boolean needsApproval = lines.stream().anyMatch(line ->
                line.discount().multiply(BigDecimal.valueOf(100))
                        .compareTo(line.lineTotal().add(line.discount()).multiply(maximum)) > 0);
        if (needsApproval) {
            throw new ConflictException("Discount exceeds the cap. Independent commercial approval is required.");
        }
    }

    private BigDecimal authorizeTerms(OrderSummary order, Confirmation confirmation) {
        if (order.paymentType() == PaymentType.CASH) {
            if (confirmation.creditExceptionId() != null || (order.totalAmount().signum() > 0 && confirmation.paymentId() == null)) {
                throw new ConflictException("A cash order requires verified customer funds or must use ordinary credit terms");
            }
            if (order.totalAmount().signum() == 0) {
                if (confirmation.paymentId() != null) throw new ConflictException("No prepaid funds are required for this order");
            } else {
                funds.requireAvailable(confirmation.paymentId(), order.customerId(), order.totalAmount());
            }
            return order.totalAmount();
        }
        if (confirmation.paymentId() != null) throw new ConflictException("Choose cash terms to commit prepaid funds");
        if (confirmation.creditExceptionId() != null) {
            var request = commercial.currentRequest(order.id(), confirmation.creditExceptionId());
            checkCreditMaterial(order, request);
            commercial.requireUnconsumedApproval(request.id(), actor());
        } else {
            var exposure = credit.get(order.customerId(), false);
            if (exposure.exposure().add(order.totalAmount()).compareTo(exposure.creditLimit()) > 0) {
                throw new ConflictException("Credit limit exceeded. Independent credit approval is required.");
            }
        }
        return BigDecimal.ZERO;
    }

    private void checkCreditMaterial(OrderSummary order, CreditException request) {
        var exposure = credit.get(order.customerId(), false);
        BigDecimal projected = exposure.exposure().add(order.totalAmount());
        if (order.paymentType() != PaymentType.CREDIT || order.version() != request.orderVersion()
                || !order.customerId().equals(request.customerId()) || order.totalAmount().compareTo(request.commercialAmount()) != 0
                || projected.compareTo(request.projectedExposure()) != 0
                || projected.subtract(exposure.creditLimit()).compareTo(request.excess()) != 0) {
            throw new ConflictException("Credit exposure or order terms changed; request a new approval");
        }
    }

    private boolean enterpriseRead() { return access.financialOversight(); }
    private boolean siteRead() { return access.hasRole("WAREHOUSE") || access.hasRole("DELIVERY_COORDINATOR"); }

    private CustomerResponse lockCustomer(UUID orderId) {
        return customers.lockForOrdering(find(orderId, false).customerId());
    }

    private OrderSummary lockOrder(UUID orderId, UUID customerId) {
        var order = find(orderId, true);
        if (!order.customerId().equals(customerId)) throw new ConflictException("The order customer changed; refresh and retry");
        return order;
    }

    private OrderDetail detail(OrderSummary order) {
        List<OrderLine> lines = orders.items(order.id());
        boolean warning = lines.stream().anyMatch(line -> inventory.orderLineBalance(line.productId(), order.warehouseId())
                .stream().anyMatch(balance -> balance.averageCostKnown()
                        && balance.averageCost().multiply(line.quantity()).compareTo(line.lineTotal()) > 0));
        return new OrderDetail(order, lines, warning);
    }

    private OrderSummary find(UUID id, boolean lock) {
        return orders.find(id, lock).orElseThrow(() -> new NotFoundException("Sales order not found"));
    }

    private void requireScope(CustomerResponse customer, boolean scoped) {
        if (scoped && !actor().equals(customer.salesRepId())) throw new NotFoundException("Customer not found");
    }

    private void requireStatus(OrderSummary order, String expected) {
        if (!expected.equals(order.status())) throw new ConflictException("The sales order must be in " + expected + " status");
    }

    private void requireActive(CustomerResponse customer) {
        if (!customer.active()) throw new ConflictException("Inactive customers cannot place orders");
    }

    private BigDecimal sum(List<BigDecimal> values) {
        return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private UUID actor() {
        return user.currentUserId().orElseThrow();
    }

    private void record(UUID id, String action, String summary) {
        audit.record(actor(), action, "SALES_ORDER", id.toString(), summary);
    }
}
