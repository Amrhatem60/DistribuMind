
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.distribumind.modules.procurement.application.service.PurchaseOrderService;
import com.distribumind.modules.procurement.presentation.dto.PurchaseOrderRequests.PurchaseOrderRequest;
import com.distribumind.modules.procurement.presentation.dto.PurchaseOrderResponses.PurchaseOrderResponse;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/v1/purchase-orders")
public class PurchaseOrderController {
  private final PurchaseOrderService service;

  public PurchaseOrderController(PurchaseOrderService service) {
    this.service = service;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAnyRole('PURCHASING','MANAGER','ADMIN')")
  public PurchaseOrderResponse create(@Valid @RequestBody PurchaseOrderRequest request) {
    return service.create(request);
  }

  @GetMapping
  public Page<PurchaseOrderResponse> list(
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
    return service.list(pageable);
  }

  @GetMapping("/{id}")
  public PurchaseOrderResponse get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasAnyRole('PURCHASING','MANAGER','ADMIN')")
  public PurchaseOrderResponse update(@PathVariable UUID id, @Valid @RequestBody PurchaseOrderRequest request) {
    return service.update(id, request);
  }

  @PostMapping("/{id}/submit")
  @PreAuthorize("hasAnyRole('PURCHASING','MANAGER','ADMIN')")
  public PurchaseOrderResponse submit(@PathVariable UUID id) {
    return service.submit(id);
  }

  @PostMapping("/{id}/approve")
  @PreAuthorize("hasRole('MANAGER')")
  public PurchaseOrderResponse approve(@PathVariable UUID id) {
    return service.approve(id);
  }

  @PostMapping("/{id}/cancel")
  @PreAuthorize("hasAnyRole('PURCHASING','MANAGER','ADMIN')")
  public PurchaseOrderResponse cancel(@PathVariable UUID id) {
    return service.cancel(id);
  }
}
