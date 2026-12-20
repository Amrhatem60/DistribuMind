
package com.distribumind.modules.procurement.presentation.controller;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.distribumind.modules.procurement.application.service.PurchaseOrderService;
import com.distribumind.modules.procurement.presentation.dto.PurchaseOrderRequests.PurchaseOrderRequest;
import com.distribumind.modules.procurement.presentation.dto.PurchaseOrderResponses.PurchaseOrderResponse;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;

@RestController
@RequestMapping("/api/v1/purchase-orders")
public class PurchaseOrderController {
  private final com.distribumind.modules.procurement.application.service.ReceivingPlanService plans;
  private final PurchaseOrderService service;

  public PurchaseOrderController(PurchaseOrderService service, com.distribumind.modules.procurement.application.service.ReceivingPlanService plans) {
    this.plans=plans;
    this.service = service;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAnyRole('PURCHASING','SUPER_ADMIN')")
  public PurchaseOrderResponse create(@Valid @RequestBody PurchaseOrderRequest request) {
    return service.create(request);
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE','SUPER_ADMIN')")
  public Page<PurchaseOrderResponse> list(
      @RequestParam(defaultValue = "false") boolean openOnly,
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
    return openOnly ? service.listOpen(pageable) : service.list(pageable);
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE','SUPER_ADMIN')")
  public PurchaseOrderResponse get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasAnyRole('PURCHASING','SUPER_ADMIN')")
  public PurchaseOrderResponse update(@PathVariable UUID id, @Valid @RequestBody PurchaseOrderRequest request) {
    return service.update(id, request);
  }

  @GetMapping("/{id}/receiving-balances")
  @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
  public java.util.List<com.distribumind.modules.procurement.application.service.ReceivingPlanService.Balance> balances(@PathVariable UUID id) {
    return plans.available(id);
  }

  @GetMapping("/{id}/receiving-plans")
  @PreAuthorize("hasAnyRole('PURCHASING','MANAGER','SUPER_ADMIN')")
  public java.util.List<com.distribumind.modules.procurement.application.service.ReceivingPlanService.Revision> plans(@PathVariable UUID id) {
    return plans.history(id);
  }

  @PostMapping("/{id}/receiving-plans")
  @PreAuthorize("hasAnyRole('PURCHASING','SUPER_ADMIN')")
  @ResponseStatus(HttpStatus.CREATED)
  public UUID propose(@PathVariable UUID id, @Valid @RequestBody com.distribumind.modules.procurement.application.service.ReceivingPlanService.Proposal proposal) {
    return plans.propose(id,proposal);
  }

  @PostMapping("/{id}/receiving-reconciliation")
  @PreAuthorize("hasAnyRole('PURCHASING','SUPER_ADMIN')")
  @ResponseStatus(HttpStatus.CREATED)
  public UUID reconcile(@PathVariable UUID id,@Valid @RequestBody
      com.distribumind.modules.procurement.application.service.ReceivingPlanService.ReconciliationRequest request) {
    return plans.proposeReconciliation(id,request);
  }

  @PostMapping("/{id}/receiving-plans/{revision}/approve")
  @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void approvePlan(@PathVariable UUID id,@PathVariable UUID revision) {
    plans.approveAmendment(id,revision);
  }

  @PostMapping("/{id}/submit")
  @PreAuthorize("hasAnyRole('PURCHASING','SUPER_ADMIN')")
  public PurchaseOrderResponse submit(@PathVariable UUID id) {
    return service.submit(id);
  }

  @PostMapping("/{id}/approve")
  @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
  public PurchaseOrderResponse approve(@PathVariable UUID id) {
    return service.approve(id);
  }

  @PostMapping("/{id}/cancel")
  @PreAuthorize("hasAnyRole('PURCHASING','MANAGER','SUPER_ADMIN')")
  public PurchaseOrderResponse cancel(@PathVariable UUID id, Authentication authentication) {
    boolean manager = authentication.getAuthorities().stream()
        .anyMatch(authority -> java.util.Set.of("ROLE_MANAGER","ROLE_SUPER_ADMIN").contains(authority.getAuthority()));
    return service.cancel(id, manager);
  }
}
