package com.distribumind.modules.delivery.application.service;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;

import static com.distribumind.modules.delivery.presentation.dto.DeliveryPlanDtos.*;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.auth.api.DeliveryDrivers;
import com.distribumind.modules.catalog.application.service.CatalogService;
import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.delivery.infrastructure.persistence.DeliveryPlanRepository;
import com.distribumind.modules.sales.api.SalesBilling;
import com.distribumind.modules.sales.application.service.SalesOrderService;
import com.distribumind.shared.document.DocumentNumberService;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class DeliveryPlanService {
    private final WarehouseAccess access;
    private final DeliveryPlanRepository plans;
    private final DeliveryDrivers drivers;
    private final SalesOrderService orders;
    private final SalesBilling fulfilments;
    private final CustomerService customers;
    private final CatalogService catalog;
    private final DocumentNumberService numbers;
    private final CurrentUserFacade user;
    private final AuditService audit;

    public DeliveryPlanService(WarehouseAccess access, DeliveryPlanRepository plans, DeliveryDrivers drivers, SalesOrderService orders,
                               SalesBilling fulfilments, CustomerService customers, CatalogService catalog,
                               DocumentNumberService numbers, CurrentUserFacade user, AuditService audit) {
        this.access = access;
        this.plans = plans;
        this.drivers = drivers;
        this.orders = orders;
        this.fulfilments = fulfilments;
        this.customers = customers;
        this.catalog = catalog;
        this.numbers = numbers;
        this.user = user;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<Driver> drivers() {
        return drivers.activeDrivers().stream().map(driver -> new Driver(driver.id(), driver.name())).toList();
    }

    @Transactional(readOnly = true)
    public List<Plan> list(boolean assignedOnly, String status, int page, int size) {
        var driversById = drivers();
        return plans.list(actor(),enterprise(),access.hasRole("DELIVERY"),siteRead(),status, (long) page * size, size)
                .stream().map(plan -> withDriver(plan, driversById)).toList();
    }

    @Transactional(readOnly = true)
    public Plan get(UUID id, boolean assignedOnly) {
        var plan = plans.find(id,actor(),!assignedOnly && enterprise(),access.hasRole("DELIVERY"),!assignedOnly && siteRead())
                .orElseThrow(() -> new NotFoundException("Delivery plan not found"));
        return withDriver(plan, drivers());
    }

    public Plan create(PlanRequest request) {
        plans.lockPlanning();
        UUID id = UUID.randomUUID();
        requireDriver(request.driverId());
        requireVehicle(request.vehicleId());
        if (plans.vehicleAlreadyPlanned(request.vehicleId(), request.plannedDate(), id)) {
            throw new ConflictException("Vehicle already has an active plan on this date");
        }
        if (new HashSet<>(request.orderIds()).size() != request.orderIds().size()) {
            throw new ConflictException("An order can appear only once in a plan");
        }
        String number = numbers.next("DELIVERY_PLAN", "DEL", request.plannedDate());
        plans.create(id, number, request);
        int sequence = 1;
        for (UUID orderId : request.orderIds()) {
            var order = orders.get(orderId, false).order();
            access.requireOperation(order.warehouseId(),"DELIVERY_COORDINATOR");
            if (!"FULFILLED".equals(order.status()) || plans.orderAlreadyPlanned(orderId)) {
                throw new ConflictException("Orders must be fully fulfilled and free of active delivery plans");
            }
            String address = customers.getForOrdering(order.customerId()).address();
            if (address == null || address.isBlank()) throw new ConflictException("A delivery address is required");
            plans.addStop(id, orderId, sequence++, address, orderWeight(orderId));
        }
        record(id, "DELIVERY_PLANNED", "Delivery plan " + number + " created");
        return get(id, false);
    }

    public Plan assign(UUID id) {
        plans.lockPlanning();
        var plan = find(id);
        requireStatus(plan, "PLANNED");
        requireVehicle(plan.vehicleId());
        requireDriver(plan.driverId());
        return advance(plan, "ASSIGNED");
    }

    public Plan dispatch(UUID id) {
        plans.lockPlanning();
        var plan = find(id);
        requireStatus(plan, "ASSIGNED");
        requireVehicle(plan.vehicleId());
        requireDriver(plan.driverId());
        plan = find(id);
        BigDecimal volumeLimit = plans.vehicleVolumeCapacity(plan.vehicleId());
        if (!"kg".equalsIgnoreCase(plan.capacityUnit()) || !positive(plan.capacity()) || !positive(volumeLimit)) {
            throw new ConflictException("Dispatch held. Enter verified vehicle load limits in kg and m3.");
        }
        var loads = plan.stops().stream()
                .map(stop -> new StopLoad(stop.id(), fulfilments.read(stop.orderId(), false).items().stream()
                        .map(item -> new LoadLine(item.productId(), item.quantity())).toList()))
                .toList();
        if (loads.isEmpty() || loads.stream().anyMatch(load -> load.lines().isEmpty())) {
            throw new ConflictException("Dispatch held. Resolve missing shipment quantities for every stop.");
        }
        var productIds = loads.stream().flatMap(load -> load.lines().stream())
                .map(LoadLine::productId).distinct().toList();
        var dimensions = plans.lockLoadDimensions(productIds);
        var measuredStops = new java.util.ArrayList<MeasuredStop>();
        BigDecimal totalWeight = BigDecimal.ZERO;
        BigDecimal totalVolume = BigDecimal.ZERO;
        for (var load : loads) {
            BigDecimal weight = BigDecimal.ZERO;
            BigDecimal volume = BigDecimal.ZERO;
            for (var line : load.lines()) {
                var measured = dimensions.get(line.productId());
                if (measured == null || !measured.verified() || !positive(measured.weightKg())
                        || !positive(measured.volumeM3()) || !positive(line.quantity())) {
                    String sku = measured == null ? line.productId().toString() : measured.sku();
                    throw new ConflictException("Dispatch held. Verify shipment quantity, kg and m3 per base unit for " + sku + ".");
                }
                weight = weight.add(line.quantity().multiply(measured.weightKg()));
                volume = volume.add(line.quantity().multiply(measured.volumeM3()));
            }
            measuredStops.add(new MeasuredStop(load.id(), weight, volume));
            totalWeight = totalWeight.add(weight);
            totalVolume = totalVolume.add(volume);
        }
        boolean overweight = totalWeight.compareTo(plan.capacity()) > 0;
        boolean overVolume = totalVolume.compareTo(volumeLimit) > 0;
        String metrics = totalWeight.toPlainString() + "/" + plan.capacity().toPlainString()
                + " kg and " + totalVolume.toPlainString() + "/" + volumeLimit.toPlainString() + " m3";
        if (overweight || overVolume) {
            String exceeded = overweight && overVolume ? "weight and volume" : overweight ? "weight" : "volume";
            throw new ConflictException("Vehicle " + exceeded + " limit exceeded (" + metrics
                    + "). Reduce the load or select an appropriately rated vehicle.");
        }
        for (var stop : measuredStops) {
            plans.updateLoad(stop.id(), stop.weight(), stop.volume());
        }
        record(id, "DELIVERY_CAPACITY_VERIFIED", "Verified load/limit: " + metrics);
        return advance(plan, "DISPATCHED");
    }

    private record LoadLine(UUID productId, BigDecimal quantity) {}
    private record StopLoad(UUID id, List<LoadLine> lines) {}
    private record MeasuredStop(UUID id, BigDecimal weight, BigDecimal volume) {}

    private static boolean positive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    public Plan finishStop(UUID id, UUID stopId, StopUpdate request) {
        plans.lockPlanning();
        var plan = get(id,true);
        requireStatus(plan, "DISPATCHED");
        if (!actor().equals(plan.driverId())) throw new NotFoundException("Delivery stop not found for this driver");
        if (!plans.finishStop(id, stopId, request)) throw new ConflictException("Only pending stops can be updated");
        audit.record(actor(), "DELIVERY_STOP_" + request.result().name(), "DELIVERY_STOP", stopId.toString(),
                "Stop in delivery plan " + plan.number() + " updated");
        return get(id, true);
    }

    public Plan complete(UUID id, CompletionRequest request) {
        plans.lockPlanning();
        var plan = find(id);
        requireStatus(plan, "DISPATCHED");
        if (plan.stops().isEmpty() || plan.stops().stream().anyMatch(stop -> "PENDING".equals(stop.status()))) {
            throw new ConflictException("Complete all stops before completing the plan");
        }
        if (request != null && request.deliveryCost() != null) plans.recordCost(id, request.deliveryCost());
        return advance(plan, "COMPLETED");
    }

    public Plan cancel(UUID id) {
        plans.lockPlanning();
        var plan = find(id);
        if (!List.of("DRAFT", "PLANNED", "ASSIGNED").contains(plan.status())) {
            throw new ConflictException("Only a delivery plan awaiting dispatch can be cancelled");
        }
        return advance(plan, "CANCELLED");
    }

    private BigDecimal orderWeight(UUID orderId) {
        var items = fulfilments.read(orderId, false).items();
        if (items.isEmpty()) return null;
        BigDecimal load = BigDecimal.ZERO;
        for (var item : items) {
            var product = catalog.getProduct(item.productId());
            BigDecimal weight = product.weight();
            if (!product.dispatchDimensionsVerified() || !positive(weight)) return null;
            load = load.add(weight.multiply(item.quantity()));
        }
        return load;
    }

    private void requireDriver(UUID id) {
        if (drivers().stream().noneMatch(driver -> driver.id().equals(id))) {
            throw new ConflictException("Assign an active DELIVERY user as the driver");
        }
    }

    private void requireVehicle(UUID id) {
        if (!plans.lockActiveVehicle(id)) throw new ConflictException("An active vehicle is required");
    }

    private void requireStatus(Plan plan, String expected) {
        if (!expected.equals(plan.status())) throw new ConflictException("Delivery plan must be in " + expected + " status");
    }

    private Plan advance(Plan plan, String status) {
        plans.transition(plan.id(), status);
        record(plan.id(), "DELIVERY_" + status, "Delivery plan " + plan.number() + " changed status");
        return get(plan.id(), false);
    }

    private boolean enterprise() { return access.hasRole("MANAGER") || access.hasRole("FINANCE"); }
    private boolean siteRead() { return access.hasRole("WAREHOUSE") || access.hasRole("DELIVERY_COORDINATOR"); }

    private Plan find(UUID id) {
        var plan = plans.find(id,actor(),false,false,true).orElseThrow(WarehouseAccess::missing);
        for (var stop : plan.stops()) access.requireOperation(access.orderSite(stop.orderId()),"DELIVERY_COORDINATOR");
        return plan;
    }

    private Plan withDriver(Plan plan, List<Driver> people) {
        String name = people.stream().filter(driver -> driver.id().equals(plan.driverId()))
                .map(Driver::name).findFirst().orElse(null);
        return new Plan(plan.id(), plan.number(), plan.plannedDate(), plan.vehicleId(), plan.registration(),
                plan.driverId(), name, plan.status(), plan.capacity(), plan.capacityUnit(), plan.dispatchedAt(),
                plan.completedAt(), plan.stops(), plan.deliveryCost());
    }

    private UUID actor() { return user.currentUserId().orElseThrow(); }

    private void record(UUID id, String action, String summary) {
        audit.record(actor(), action, "DELIVERY_PLAN", id.toString(), summary);
    }
}
