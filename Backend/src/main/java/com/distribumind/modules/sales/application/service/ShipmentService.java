package com.distribumind.modules.sales.application.service;

import static com.distribumind.modules.sales.presentation.dto.ShipmentDtos.*;
import com.distribumind.modules.catalog.application.service.CatalogService;
import com.distribumind.modules.inventory.api.InventoryFacade;
import com.distribumind.modules.sales.infrastructure.persistence.SalesCommercialRepository;
import com.distribumind.modules.sales.infrastructure.persistence.SalesOrderRepository;
import com.distribumind.modules.sales.infrastructure.persistence.ShipmentRepository;
import com.distribumind.modules.sales.presentation.dto.SalesOrderDtos.OrderSummary;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ShipmentService {
    private final SalesOrderRepository orders;
    private final SalesCommercialRepository commercial;
    private final ShipmentRepository shipments;
    private final WarehouseAccess access;
    private final FulfilmentService fulfilments;
    private final CatalogService catalog;
    private final SalesOrderReservationService reservations;
    private final InventoryFacade inventory;

    public ShipmentService(SalesOrderRepository orders, SalesCommercialRepository commercial, ShipmentRepository shipments,
                           WarehouseAccess access, FulfilmentService fulfilments, CatalogService catalog,
                           SalesOrderReservationService reservations, InventoryFacade inventory) {
        this.orders = orders;
        this.commercial = commercial;
        this.shipments = shipments;
        this.access = access;
        this.fulfilments = fulfilments;
        this.catalog = catalog;
        this.reservations = reservations;
        this.inventory = inventory;
    }

    @Transactional(readOnly = true)
    public List<Shipment> forOrder(UUID order) {
        return shipments.orderShipments(order);
    }

    @Transactional(readOnly = true)
    public List<Shipment> ready() {
        return shipments.ready(access.actor());
    }

    public Shipment pick(UUID orderId, UUID key, PickRequest request) {
        OrderSummary order = lock(orderId, "WAREHOUSE");
        var requested = new HashMap<UUID, BigDecimal>();
        for (var line : request.items()) {
            if (line.quantity().signum() <= 0 || requested.putIfAbsent(line.orderItemId(), line.quantity()) != null) {
                throw new ConflictException("Select positive quantities from distinct order lines");
            }
        }
        String reason = request.shortageReason() == null || request.shortageReason().isBlank() ? null : request.shortageReason().strip();
        var prior = shipments.find(key);
        if (prior.isPresent()) {
            var saved = prior.get();
            if (!orderId.equals(saved.orderId()) || saved.lines().size() != requested.size()
                    || !Objects.equals(saved.shortageReason(), reason)
                    || !Objects.equals(shipments.requestedVersion(key), request.expectedVersion())
                    || saved.lines().stream().anyMatch(line -> line.quantity().compareTo(
                            requested.getOrDefault(line.orderItemId(), BigDecimal.ZERO)) != 0)) {
                throw new ConflictException("This shipment key was used for a different pick");
            }
            return saved;
        }
        if (!List.of("CONFIRMED", "PARTIALLY_FULFILLED").contains(order.status())
                || (request.expectedVersion() != null && request.expectedVersion() != order.version())) {
            throw new ConflictException("Refresh the open sales order before picking");
        }
        var picked = new ArrayList<Line>();
        boolean partial = false;
        for (var item : orders.items(orderId)) {
            var quantity = requested.getOrDefault(item.id(), BigDecimal.ZERO);
            var available = item.reservedQty().subtract(shipments.staged(item.id()));
            if (quantity.compareTo(available) > 0 || quantity.compareTo(item.quantity().subtract(item.fulfilledQty())) > 0) {
                throw new ConflictException("The pick exceeds the order's unstaged reservation");
            }
            partial |= quantity.compareTo(available) < 0;
            if (quantity.signum() > 0) {
                catalog.requireOrderQuantity(item.productId(), quantity);
                picked.add(new Line(item.id(), item.productId(), quantity));
            }
        }
        if (picked.isEmpty() || picked.size() != requested.size() || (partial && reason == null)) {
            throw new ConflictException("Choose valid order lines and a reason for a partial pick");
        }
        shipments.create(key, orderId, access.actor(), reason, request.expectedVersion(), picked);
        return get(key);
    }

    public Shipment pack(UUID orderId, UUID id) {
        var order = lock(orderId, "WAREHOUSE");
        var shipment = get(id);
        requireOrder(orderId, shipment);
        if ("PACKED".equals(shipment.status())) return shipment;
        requireStatus(shipment, "PICKED");
        shipments.pack(id, access.assignmentId(order.warehouseId(), false));
        return get(id);
    }

    public Shipment cancel(UUID orderId, UUID id) {
        lock(orderId, "WAREHOUSE");
        var shipment = get(id);
        requireOrder(orderId, shipment);
        if ("CANCELLED".equals(shipment.status())) return shipment;
        if (!List.of("PICKED", "PACKED").contains(shipment.status()) || shipments.attached(id)) {
            throw new ConflictException("Only unplanned, unshipped warehouse work can be cancelled");
        }
        shipments.transition(id, "CANCELLED", null);
        return get(id);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Shipment forPlanning(UUID id) {
        var shipment = get(id);
        lock(shipment.orderId(), "DELIVERY_COORDINATOR");
        shipment = get(id);
        requireStatus(shipment, "PACKED");
        if (shipments.attached(id)) throw new ConflictException("The shipment is already on a delivery plan");
        return shipment;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Shipment forDispatch(UUID id) {
        var shipment = get(id);
        lock(shipment.orderId(), "DELIVERY_COORDINATOR");
        shipment = get(id);
        requireStatus(shipment, "PACKED");
        if (!shipments.currentPackAuthorization(id)) throw new ConflictException("Warehouse release is no longer authorized");
        return shipment;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockDispatchPools(List<Shipment> packed) {
        packed.stream().map(Shipment::orderId).distinct().sorted().forEach(reservations::lockOrderItems);
        inventory.lockStock(packed.stream().flatMap(shipment -> shipment.lines().stream()
                .map(line -> new InventoryFacade.StockKey(shipment.warehouseId(), line.productId()))).toList());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void dispatch(UUID id, UUID stopId) {
        var packed = forDispatch(id);
        if (!shipments.dispatchLoadVerified(id, stopId)) throw new ConflictException("Shipment load safety evidence required");
        var order = orders.find(packed.orderId(), true).orElseThrow(WarehouseAccess::missing);
        fulfilments.dispatch(order, id, packed.lines());
        shipments.transition(id, "DISPATCHED", null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordOutcome(UUID id, boolean delivered) {
        access.lockActiveRole(access.hasRole("SUPER_ADMIN") ? "SUPER_ADMIN" : "DELIVERY");
        if (!shipments.assignedOutcomeActor(id, access.actor())) throw WarehouseAccess.missing();
        var shipment = get(id);
        requireStatus(shipment, "DISPATCHED");
        shipments.transition(id, delivered ? "DELIVERED" : "FAILED_HELD", delivered ? access.actor() : null);
    }

    private OrderSummary lock(UUID id, String role) {
        access.requireOperation(access.orderSite(id), role);
        var order = orders.find(id, true).orElseThrow(WarehouseAccess::missing);
        if (commercial.terms(id).isEmpty()) throw new ConflictException("Historical order requires reconciliation before shipment");
        return order;
    }

    private Shipment get(UUID id) {
        return shipments.find(id).orElseThrow(WarehouseAccess::missing);
    }

    private void requireOrder(UUID order, Shipment shipment) {
        if (!order.equals(shipment.orderId())) throw WarehouseAccess.missing();
    }

    private void requireStatus(Shipment shipment, String expected) {
        if (!expected.equals(shipment.status())) throw new ConflictException("Shipment must be " + expected);
    }
}
