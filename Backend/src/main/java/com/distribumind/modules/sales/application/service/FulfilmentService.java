package com.distribumind.modules.sales.application.service;
import com.distribumind.modules.inventory.api.RetryInventoryTransaction;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;

import static com.distribumind.modules.sales.presentation.dto.FulfilmentDtos.*;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.inventory.api.InventoryFacade;
import com.distribumind.modules.sales.infrastructure.persistence.FulfilmentRepository;
import com.distribumind.modules.sales.infrastructure.persistence.SalesOrderRepository;
import com.distribumind.shared.document.DocumentNumberService;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FulfilmentService {
    private final WarehouseAccess access;
    private final SalesOrderRepository orders;
    private final FulfilmentRepository fulfilments;
    private final SalesOrderReservationService reservations;
    private final InventoryFacade inventory;
    private final DocumentNumberService numbers;
    private final AuditService audit;
    private final CurrentUserFacade user;

    public FulfilmentService(WarehouseAccess access, SalesOrderRepository orders, FulfilmentRepository fulfilments,
                             SalesOrderReservationService reservations, InventoryFacade inventory,
                             DocumentNumberService numbers, AuditService audit, CurrentUserFacade user) {
        this.access = access;
        this.orders = orders;
        this.fulfilments = fulfilments;
        this.reservations = reservations;
        this.inventory = inventory;
        this.numbers = numbers;
        this.audit = audit;
        this.user = user;
    }

    @Transactional
    @RetryInventoryTransaction
    public Fulfilment post(UUID orderId, UUID key, IssueRequest request) {
        var order = orders.find(orderId, true).orElseThrow(() -> new NotFoundException("Sales order not found"));
        access.requireOperation(order.warehouseId(),"WAREHOUSE");
        var requested = new HashMap<UUID, BigDecimal>();
        for (IssueLine line : request.items()) {
            if (requested.putIfAbsent(line.orderItemId(), line.quantity()) != null) {
                throw new ConflictException("A sales order item can appear only once per fulfilment");
            }
        }
        var previous = fulfilments.find(key);
        if (previous.isPresent()) {
            var result = previous.get();
            boolean same = result.orderId().equals(orderId) && result.items().size() == requested.size()
                    && java.util.Objects.equals(fulfilments.requestedVersion(key), request.expectedVersion())
                    && result.items().stream().allMatch(item ->
                    item.quantity().compareTo(requested.getOrDefault(item.orderItemId(), BigDecimal.ZERO)) == 0);
            if (!same) throw new ConflictException("This idempotency key was used for a different fulfilment");
            return result;
        }
        throw new ConflictException("New stock issues require a packed shipment and verified vehicle dispatch");
    }

    Fulfilment dispatch(com.distribumind.modules.sales.presentation.dto.SalesOrderDtos.OrderSummary order, UUID key,
                        List<com.distribumind.modules.sales.presentation.dto.ShipmentDtos.Line> packed) {
        UUID orderId = order.id();
        if (!List.of("CONFIRMED", "PARTIALLY_FULFILLED").contains(order.status())) {
            throw new ConflictException("Only confirmed or partially fulfilled sales orders can be fulfilled");
        }
        var requested = new HashMap<UUID, BigDecimal>();
        for (var line : packed) requested.put(line.orderItemId(), line.quantity());
        var items = orders.items(orderId);
        if (items.stream().filter(item -> requested.containsKey(item.id())).count() != requested.size()) {
            throw new ConflictException("An item does not belong to this sales order");
        }

        UUID actor = user.currentUserId().orElseThrow();
        String number = numbers.next("FULFILMENT", "FUL", LocalDate.now(ZoneId.of("Africa/Cairo")));
        fulfilments.create(key, number, orderId, order.warehouseId(), actor, order.version(), order.version());
        reservations.lockPools(orderId, items.stream().filter(item -> requested.containsKey(item.id()))
                .map(item -> new InventoryFacade.StockKey(order.warehouseId(), item.productId())).toList());
        boolean completed = true;
        for (var item : items) {
            BigDecimal remaining = item.quantity().subtract(item.fulfilledQty());
            BigDecimal quantity = requested.getOrDefault(item.id(), BigDecimal.ZERO);
            if (quantity.compareTo(remaining) > 0) throw new ConflictException("Quantity exceeds the unfulfilled amount");
            if (quantity.compareTo(remaining) < 0) completed = false;
            if (quantity.signum() == 0) continue;
            if (quantity.compareTo(item.reservedQty()) > 0) throw new ConflictException("Packed stock exceeds order reservation");
            reservations.releaseOrderItem(key, item.id(), quantity);
            UUID operation = inventory.issueForFulfilment(key, item.id(), item.productId(), order.warehouseId(), quantity);
            fulfilments.addLine(key, item.id(), item.productId(), quantity, operation, item.fulfilledQty());
        }
        orders.transition(orderId, completed ? "FULFILLED" : "PARTIALLY_FULFILLED");
        audit.record(actor, "SALES_FULFILMENT_POSTED", "FULFILMENT", key.toString(), "Fulfilment " + number + " posted");
        return fulfilments.find(key).orElseThrow();
    }

    @Transactional(readOnly = true)
    public List<Fulfilment> forOrder(UUID orderId, boolean showCost) {
        return fulfilments.forOrder(orderId, showCost);
    }
}
