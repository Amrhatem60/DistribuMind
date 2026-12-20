package com.distribumind.modules.sales.presentation.controller;

import static com.distribumind.modules.sales.presentation.dto.SalesOrderDtos.*;

import com.distribumind.modules.sales.application.service.SalesOrderService;
import com.distribumind.modules.sales.application.service.FulfilmentService;
import com.distribumind.modules.sales.application.service.ShipmentService;
import com.distribumind.modules.sales.presentation.dto.ShipmentDtos.PickRequest;
import com.distribumind.modules.sales.presentation.dto.ShipmentDtos.Shipment;
import com.distribumind.modules.sales.presentation.dto.FulfilmentDtos.Fulfilment;
import com.distribumind.modules.sales.presentation.dto.FulfilmentDtos.IssueRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sales-orders")
@PreAuthorize("hasAnyRole('MANAGER','SALES_REP','WAREHOUSE','FINANCE','DELIVERY_COORDINATOR','SUPER_ADMIN')")
public class SalesOrderController {
    private static final Set<String> GLOBAL_READ = Set.of("ROLE_MANAGER", "ROLE_WAREHOUSE", "ROLE_FINANCE", "ROLE_DELIVERY_COORDINATOR", "ROLE_SUPER_ADMIN");
    private final SalesOrderService orders;
    private final FulfilmentService fulfilments;
    private final ShipmentService shipments;

    public SalesOrderController(SalesOrderService orders, FulfilmentService fulfilments, ShipmentService shipments) {
        this.orders = orders;
        this.fulfilments = fulfilments;
        this.shipments = shipments;
    }

    @GetMapping
    public List<OrderSummary> list(Authentication auth, @RequestParam(defaultValue = "0") @Min(0) int page,
                                   @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                   @RequestParam(defaultValue = "false") boolean fulfilmentQueue) {
        return orders.list(scoped(auth), page, size, fulfilmentQueue);
    }

    @GetMapping("/{id}")
    public OrderDetail get(@PathVariable UUID id, Authentication auth) {
        return orders.get(id, scoped(auth));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP','SUPER_ADMIN')")
    public OrderDetail create(@Valid @RequestBody DraftRequest request, Authentication auth) {
        return orders.saveDraft(null, request, !manager(auth));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP','SUPER_ADMIN')")
    public OrderDetail update(@PathVariable UUID id, @Valid @RequestBody DraftRequest request, Authentication auth) {
        return orders.saveDraft(id, request, !manager(auth));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP','SUPER_ADMIN')")
    public OrderDetail confirm(@PathVariable UUID id, @Valid @RequestBody Confirmation request, Authentication auth) {
        return orders.confirm(id, request, manager(auth));
    }

    @PostMapping("/{id}/credit-exceptions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP','SUPER_ADMIN')")
    public CreditException requestCreditException(@PathVariable UUID id, @Valid @RequestBody CreditExceptionRequest request,
                                                  Authentication auth) {
        return orders.requestCreditException(id, request.reason(), manager(auth));
    }

    @PostMapping("/{id}/credit-exceptions/{requestId}/approve")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public CreditException approveCreditException(@PathVariable UUID id, @PathVariable UUID requestId) {
        return orders.approveCreditException(id, requestId);
    }

    @GetMapping("/{id}/credit-exceptions")
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP','FINANCE','SUPER_ADMIN')")
    public List<CreditExceptionView> creditExceptions(@PathVariable UUID id) {
        return orders.creditExceptions(id);
    }

    @GetMapping("/{id}/prepayments")
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP','SUPER_ADMIN')")
    public List<com.distribumind.modules.finance.api.PrepaidFunds.AvailablePayment> availablePayments(
            @PathVariable UUID id, Authentication auth) {
        return orders.availablePayments(id, manager(auth));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP','SUPER_ADMIN')")
    public OrderDetail cancel(@PathVariable UUID id, @Valid @RequestBody Cancellation request, Authentication auth) {
        return orders.cancel(id, request.reason(), !manager(auth));
    }

    @PostMapping("/{id}/close-remainder")
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP','SUPER_ADMIN')")
    public OrderDetail closeRemainder(@PathVariable UUID id, @Valid @RequestBody Cancellation request, Authentication auth) {
        return orders.closeRemainder(id, request.reason(), !manager(auth));
    }

    @GetMapping("/{id}/shipments")
    public List<Shipment> shipments(@PathVariable UUID id, Authentication auth) {
        orders.get(id, scoped(auth));
        return shipments.forOrder(id);
    }

    @PostMapping("/{id}/shipments")
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public Shipment pick(@PathVariable UUID id, @RequestHeader("Idempotency-Key") UUID key, @Valid @RequestBody PickRequest request) {
        return shipments.pick(id, key, request);
    }

    @PostMapping("/{id}/shipments/{shipmentId}/pack")
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public Shipment pack(@PathVariable UUID id, @PathVariable UUID shipmentId) {
        return shipments.pack(id, shipmentId);
    }

    @PostMapping("/{id}/shipments/{shipmentId}/cancel")
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public Shipment cancelShipment(@PathVariable UUID id, @PathVariable UUID shipmentId) {
        return shipments.cancel(id, shipmentId);
    }

    @PostMapping("/{id}/fulfil")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public Fulfilment fulfil(@PathVariable UUID id, @RequestHeader("Idempotency-Key") UUID key,
                            @Valid @RequestBody IssueRequest request) {
        return fulfilments.post(id, key, request);
    }

    @GetMapping("/{id}/fulfilments")
    public List<Fulfilment> fulfilments(@PathVariable UUID id, Authentication auth) {
        orders.get(id, scoped(auth));
        boolean cost = auth.getAuthorities().stream().anyMatch(authority ->
                Set.of("ROLE_MANAGER", "ROLE_WAREHOUSE", "ROLE_FINANCE", "ROLE_SUPER_ADMIN").contains(authority.getAuthority()));
        return fulfilments.forOrder(id, cost);
    }

    private boolean manager(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(authority -> Set.of("ROLE_MANAGER","ROLE_SUPER_ADMIN").contains(authority.getAuthority()));
    }

    private boolean scoped(Authentication auth) {
        return auth.getAuthorities().stream().noneMatch(authority -> GLOBAL_READ.contains(authority.getAuthority()));
    }
}
