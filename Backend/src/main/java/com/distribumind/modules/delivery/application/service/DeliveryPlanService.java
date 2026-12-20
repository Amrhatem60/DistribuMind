package com.distribumind.modules.delivery.application.service;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;

import static com.distribumind.modules.delivery.presentation.dto.DeliveryPlanDtos.*;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.auth.api.DeliveryDrivers;
import com.distribumind.modules.customers.application.service.CustomerService;
import com.distribumind.modules.delivery.infrastructure.persistence.DeliveryPlanRepository;
import com.distribumind.modules.inventory.api.RetryInventoryTransaction;
import com.distribumind.modules.sales.application.service.ShipmentService;
import com.distribumind.modules.sales.presentation.dto.ShipmentDtos.Shipment;
import com.distribumind.shared.document.DocumentNumberService;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class DeliveryPlanService {
    private final WarehouseAccess access;
    private final DeliveryPlanRepository plans;
    private final DeliveryDrivers drivers;
    private final ShipmentService shipments;
    private final CustomerService customers;
    private final DocumentNumberService numbers;
    private final CurrentUserFacade user;
    private final AuditService audit;

    public DeliveryPlanService(WarehouseAccess access, DeliveryPlanRepository plans, DeliveryDrivers drivers,
                               ShipmentService shipments, CustomerService customers,
                               DocumentNumberService numbers, CurrentUserFacade user, AuditService audit) {
        this.access = access;
        this.plans = plans;
        this.drivers = drivers;
        this.shipments = shipments;
        this.customers = customers;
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

    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('MANAGER','WAREHOUSE','FINANCE','SUPER_ADMIN')")
    public DeliveryPlanRepository.DashboardCounts dashboardCounts(UUID site, LocalDate from, LocalDate to) {
        return plans.dashboardCounts(actor(), enterprise(), siteRead(), site, from, to);
    }

    @Transactional(readOnly = true)
    public Plan get(UUID id, boolean assignedOnly) {
        var plan = plans.find(id,actor(),!assignedOnly && enterprise(),(access.hasRole("DELIVERY") || access.hasRole("SUPER_ADMIN")),!assignedOnly && siteRead())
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
        if (request.shipmentIds().stream().distinct().count() != request.shipmentIds().size()) {
            throw new ConflictException("A shipment can appear only once in a plan");
        }
        String number = numbers.next("DELIVERY_PLAN", "DEL", request.plannedDate());
        plans.create(id, number, request);
        int sequence = 1;
        for (UUID shipmentId : request.shipmentIds()) {
            var packed = shipments.forPlanning(shipmentId);
            String address = customers.getForOrdering(packed.customerId()).address();
            if (address == null || address.isBlank()) throw new ConflictException("A delivery address is required");
            plans.addStop(id, packed.orderId(), packed.id(), sequence++, address);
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

    @RetryInventoryTransaction
    public Plan dispatch(UUID id) {
        plans.lockPlanning();
        var plan = find(id);
        if ("DISPATCHED".equals(plan.status()) || "COMPLETED".equals(plan.status())) return plan;
        requireStatus(plan, "ASSIGNED");
        requireVehicle(plan.vehicleId());
        requireDriver(plan.driverId());
        plan = find(id);
        BigDecimal volumeLimit = plans.vehicleVolumeCapacity(plan.vehicleId());
        if (!"kg".equalsIgnoreCase(plan.capacityUnit()) || !positive(plan.capacity()) || !positive(volumeLimit)) {
            throw new ConflictException("Dispatch held. Enter verified vehicle load limits in kg and m3.");
        }
        if (plan.stops().stream().anyMatch(stop -> stop.shipmentId() == null)) {
            throw new ConflictException("Dispatch held. Historical plan requires shipment reconciliation.");
        }
        var packed = plan.stops().stream().map(Stop::shipmentId).map(shipments::forDispatch)
                .collect(Collectors.toMap(Shipment::id, Function.identity()));
        var loads = plan.stops().stream()
                .map(stop -> new StopLoad(stop.id(), stop.shipmentId(), packed.get(stop.shipmentId()).lines().stream()
                        .map(line -> new LoadLine(line.productId(), line.quantity())).toList()))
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
            measuredStops.add(new MeasuredStop(load.id(), load.shipment(), weight, volume));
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
        shipments.lockDispatchPools(List.copyOf(packed.values()));
        for (var stop : measuredStops) {
            plans.updateLoad(stop.id(), stop.weight(), stop.volume());
            shipments.dispatch(stop.shipment(), stop.id());
            plans.linkDispatch(stop.id(), stop.shipment());
        }
        record(id, "DELIVERY_CAPACITY_VERIFIED", "Verified load/limit: " + metrics);
        return advance(plan, "DISPATCHED");
    }

    private record LoadLine(UUID productId, BigDecimal quantity) {}
    private record StopLoad(UUID id, UUID shipment, List<LoadLine> lines) {}
    private record MeasuredStop(UUID id, UUID shipment, BigDecimal weight, BigDecimal volume) {}

    private static boolean positive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    public Plan finishStop(UUID id, UUID stopId, StopUpdate request) {
        access.lockActiveRole(access.hasRole("SUPER_ADMIN") ? "SUPER_ADMIN" : "DELIVERY");
        plans.lockPlanning();
        var plan = get(id,true);
        if (!actor().equals(plan.driverId())) throw new NotFoundException("Delivery stop not found for this driver");
        var stop = plan.stops().stream().filter(candidate -> candidate.id().equals(stopId)).findFirst()
                .orElseThrow(() -> new NotFoundException("Delivery stop not found"));
        if (stop.shipmentId() == null || !stop.shipmentId().equals(stop.fulfilmentId())) {
            throw new ConflictException("Delivery held. Shipment custody evidence is missing.");
        }
        if (request.proofReference() == null || request.proofReference().isBlank()) {
            throw new ConflictException("Provide a delivery proof or failure reference");
        }
        String proof = request.proofReference().strip();
        if (request.result().name().equals(stop.status()) && proof.equals(stop.proofReference())) return plan;
        requireStatus(plan, "DISPATCHED");
        if (!plans.finishStop(id, stopId, new StopUpdate(request.result(), proof))) {
            throw new ConflictException("Only pending stops can be updated");
        }
        shipments.recordOutcome(stop.shipmentId(), request.result() == StopResult.DELIVERED);
        audit.record(actor(), "DELIVERY_STOP_" + request.result().name(), "DELIVERY_STOP", stopId.toString(),
                "Stop in delivery plan " + plan.number() + " updated");
        return get(id, true);
    }

    public Plan complete(UUID id, CompletionRequest request) {
        plans.lockPlanning();
        var plan = find(id);
        requireStatus(plan, "DISPATCHED");
        if (plan.stops().isEmpty() || plan.stops().stream().anyMatch(stop -> !"DELIVERED".equals(stop.status()))) {
            throw new ConflictException("The plan stays held until every shipment is delivered or its custody is reconciled");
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

    @Transactional(readOnly = true)
    public List<Shipment> readyShipments() { return shipments.ready(); }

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

    private boolean enterprise() { return access.financialOversight(); }
    private boolean siteRead() { return access.hasRole("WAREHOUSE") || access.hasRole("DELIVERY_COORDINATOR"); }

    private Plan find(UUID id) {
        var plan = plans.find(id,actor(),access.hasRole("SUPER_ADMIN"),false,true).orElseThrow(WarehouseAccess::missing);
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
