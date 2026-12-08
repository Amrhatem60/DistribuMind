package com.distribumind.modules.sales.presentation.controller;

import static com.distribumind.modules.sales.presentation.dto.SalesOrderDtos.*;

import com.distribumind.modules.sales.application.service.SalesOrderService;
import com.distribumind.modules.sales.application.service.FulfilmentService;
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
@PreAuthorize("hasAnyRole('MANAGER','SALES_REP','WAREHOUSE','FINANCE','DELIVERY_COORDINATOR')")
public class SalesOrderController {
    private static final Set<String> GLOBAL_READ = Set.of("ROLE_MANAGER", "ROLE_WAREHOUSE", "ROLE_FINANCE", "ROLE_DELIVERY_COORDINATOR");
    private final SalesOrderService orders;
    private final FulfilmentService fulfilments;

    public SalesOrderController(SalesOrderService orders, FulfilmentService fulfilments) {
        this.orders = orders;
        this.fulfilments = fulfilments;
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
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP')")
    public OrderDetail create(@Valid @RequestBody DraftRequest request, Authentication auth) {
        return orders.saveDraft(null, request, !manager(auth));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP')")
    public OrderDetail update(@PathVariable UUID id, @Valid @RequestBody DraftRequest request, Authentication auth) {
        return orders.saveDraft(id, request, !manager(auth));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP')")
    public OrderDetail confirm(@PathVariable UUID id, @Valid @RequestBody Confirmation request, Authentication auth) {
        return orders.confirm(id, request, manager(auth));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('MANAGER','SALES_REP')")
    public OrderDetail cancel(@PathVariable UUID id, @Valid @RequestBody Cancellation request, Authentication auth) {
        return orders.cancel(id, request.reason(), !manager(auth));
    }

    @PostMapping("/{id}/fulfil")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('WAREHOUSE')")
    public Fulfilment fulfil(@PathVariable UUID id, @RequestHeader("Idempotency-Key") UUID key,
                            @Valid @RequestBody IssueRequest request) {
        return fulfilments.post(id, key, request);
    }

    @GetMapping("/{id}/fulfilments")
    public List<Fulfilment> fulfilments(@PathVariable UUID id, Authentication auth) {
        orders.get(id, scoped(auth));
        boolean cost = auth.getAuthorities().stream().anyMatch(authority ->
                Set.of("ROLE_MANAGER", "ROLE_WAREHOUSE", "ROLE_FINANCE").contains(authority.getAuthority()));
        return fulfilments.forOrder(id, cost);
    }

    private boolean manager(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(authority -> authority.getAuthority().equals("ROLE_MANAGER"));
    }

    private boolean scoped(Authentication auth) {
        return auth.getAuthorities().stream().noneMatch(authority -> GLOBAL_READ.contains(authority.getAuthority()));
    }
}
