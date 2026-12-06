package com.distribumind.modules.sales.application.service;

import static com.distribumind.modules.sales.presentation.dto.SalesOrderDtos.*;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.catalog.application.service.CatalogService;
import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.customers.presentation.dto.CustomerDtos.CustomerResponse;
import com.distribumind.modules.finance.application.service.CreditExposureService;
import com.distribumind.modules.inventory.application.service.InventoryService;
import com.distribumind.modules.pricing.application.service.PricingService;
import com.distribumind.modules.sales.infrastructure.persistence.SalesOrderRepository;
import com.distribumind.modules.warehouses.application.service.WarehouseService;
import com.distribumind.shared.document.DocumentNumberService;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.shared.settings.SystemSettingsService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SalesOrderService {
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

    public SalesOrderService(SalesOrderRepository orders, CatalogService catalog, CustomerService customers,
                             WarehouseService warehouses, PricingService pricing, CreditExposureService credit,
                             InventoryService inventory, SalesOrderReservationService reservations,
                             SystemSettingsService settings, DocumentNumberService numbers, CurrentUserFacade user,
                             AuditService audit) {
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
    }

    @Transactional(readOnly = true)
    public List<OrderSummary> list(boolean scoped, int page, int size, boolean fulfilmentQueue) {
        return orders.list(scoped ? customers.assignedCustomerIds(actor()) : null, page, size, fulfilmentQueue);
    }

    @Transactional(readOnly = true)
    public OrderDetail get(UUID id, boolean scoped) {
        OrderSummary order = find(id, false);
        requireScope(customers.getForOrdering(order.customerId()), scoped);
        return detail(order);
    }

    public OrderDetail saveDraft(UUID id, DraftRequest request, boolean scoped) {
        OrderSummary existing = id == null ? null : find(id, true);
        if (existing != null) {
            requireScope(customers.getForOrdering(existing.customerId()), scoped);
            requireStatus(existing, "DRAFT");
        }
        CustomerResponse customer = customers.lockForOrdering(request.customerId());
        requireScope(customer, scoped);
        requireActive(customer);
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
                request.paymentType(), "DRAFT", total.add(discounts), discounts, total);
        if (existing == null) orders.create(order, customer.salesRepId());
        else orders.updateDraft(order, customer.salesRepId());
        orders.replaceItems(orderId, lines);
        return detail(order);
    }

    public OrderDetail confirm(UUID id, Confirmation confirmation, boolean manager) {
        OrderSummary order = find(id, true);
        requireStatus(order, "DRAFT");
        CustomerResponse customer = customers.lockForOrdering(order.customerId());
        requireScope(customer, !manager);
        requireActive(customer);
        warehouses.requireActive(order.warehouseId());
        List<OrderLine> lines = orders.items(id);
        if (lines.isEmpty()) throw new ConflictException("The order has no items");
        approveDiscounts(order, lines, confirmation.discountReason(), manager);
        approveCredit(order, confirmation.creditReason(), manager);
        boolean reserve = settings.reservationEnabled();
        for (OrderLine line : lines) {
            catalog.requireOrderQuantity(line.productId(), line.quantity());
            boolean available = reserve ? reservations.reserveOrderItem(line.id(), line.quantity())
                    : available(line, order.warehouseId());
            if (!available) throw new ConflictException("Insufficient available stock for order item " + line.productId());
        }
        orders.transition(id, "CONFIRMED");
        record(id, "SALES_ORDER_CONFIRMED", "Sales order " + order.orderNumber() + " confirmed");
        return detail(find(id, false));
    }

    public OrderDetail cancel(UUID id, String reason, boolean scoped) {
        OrderSummary order = find(id, true);
        requireScope(customers.getForOrdering(order.customerId()), scoped);
        if (!List.of("DRAFT", "CONFIRMED").contains(order.status())) {
            throw new ConflictException("Only draft and unfulfilled confirmed orders can be cancelled");
        }
        for (OrderLine line : orders.items(id)) {
            if (line.fulfilledQty().signum() != 0) throw new ConflictException("The order already has fulfilled stock");
            if (line.reservedQty().signum() > 0) reservations.releaseOrderItem(line.id(), line.reservedQty());
        }
        orders.transition(id, "CANCELLED");
        record(id, "SALES_ORDER_CANCELLED", reason.strip());
        return detail(find(id, false));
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

    private void approveDiscounts(OrderSummary order, List<OrderLine> lines, String reason, boolean manager) {
        BigDecimal maximum = settings.maxDiscountPercentage();
        boolean needsApproval = lines.stream().anyMatch(line ->
                line.discount().multiply(BigDecimal.valueOf(100))
                        .compareTo(line.lineTotal().add(line.discount()).multiply(maximum)) > 0);
        if (needsApproval) {
            requireOverride(manager, reason, "A manager reason is required for discounts above the configured cap");
            record(order.id(), "SALES_DISCOUNT_APPROVED", reason.strip());
        }
    }

    private void approveCredit(OrderSummary order, String reason, boolean manager) {
        if (order.paymentType() == PaymentType.CASH) return;
        var exposure = credit.get(order.customerId(), false);
        BigDecimal projected = exposure.exposure().add(order.totalAmount());
        if (projected.compareTo(exposure.creditLimit()) > 0) {
            requireOverride(manager, reason, "Credit limit exceeded. A manager reason is required to confirm.");
            orders.creditOverride(order, actor(), exposure.creditLimit(), projected, reason.strip());
            record(order.id(), "SALES_CREDIT_OVERRIDE_APPROVED", reason.strip());
        }
    }

    private void requireOverride(boolean manager, String reason, String message) {
        if (!manager || reason == null || reason.isBlank()) throw new ConflictException(message);
    }

    private boolean available(OrderLine line, UUID warehouse) {
        return inventory.balances(line.productId(), warehouse).stream()
                .anyMatch(balance -> balance.availableQuantity().compareTo(line.quantity()) >= 0);
    }

    private OrderDetail detail(OrderSummary order) {
        List<OrderLine> lines = orders.items(order.id());
        boolean warning = lines.stream().anyMatch(line -> inventory.balances(line.productId(), order.warehouseId())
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
