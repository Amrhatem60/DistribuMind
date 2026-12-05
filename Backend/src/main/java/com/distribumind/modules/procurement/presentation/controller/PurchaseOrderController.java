package com.distribumind.modules.procurement.presentation.controller;
import com.distribumind.modules.procurement.presentation.dto.PurchaseOrderRequests.PurchaseOrderRequest;
import com.distribumind.modules.procurement.presentation.dto.PurchaseOrderResponses.PurchaseOrderResponse;
import com.distribumind.modules.procurement.application.service.PurchaseOrderService;
import jakarta.validation.Valid;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;
@RestController @RequestMapping("/api/v1/purchase-orders")
public class PurchaseOrderController {
 private final PurchaseOrderService service; public PurchaseOrderController(PurchaseOrderService service){this.service=service;}
 @PostMapping @ResponseStatus(HttpStatus.CREATED) public PurchaseOrderResponse create(@Valid @RequestBody PurchaseOrderRequest request){return service.create(request);}
 @GetMapping public Page<PurchaseOrderResponse> list(@PageableDefault(size=20,sort="createdAt",direction=Sort.Direction.DESC) Pageable pageable){return service.list(pageable);}
 @GetMapping("/{id}") public PurchaseOrderResponse get(@PathVariable UUID id){return service.get(id);}
 @PutMapping("/{id}") public PurchaseOrderResponse update(@PathVariable UUID id,@Valid @RequestBody PurchaseOrderRequest request){return service.update(id,request);}
 @PostMapping("/{id}/submit") public PurchaseOrderResponse submit(@PathVariable UUID id){return service.submit(id);}
 @PostMapping("/{id}/approve") public PurchaseOrderResponse approve(@PathVariable UUID id){return service.approve(id);}
 @PostMapping("/{id}/cancel") public PurchaseOrderResponse cancel(@PathVariable UUID id){return service.cancel(id);}
}
