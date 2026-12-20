package com.distribumind.modules.procurement.presentation.controller.receiving;
import com.distribumind.modules.procurement.presentation.dto.receiving.GoodsReceiptRequests.GoodsReceiptRequest;import com.distribumind.modules.procurement.presentation.dto.receiving.GoodsReceiptResponses.GoodsReceiptResponse;import com.distribumind.modules.procurement.application.service.receiving.GoodsReceiptService;
import jakarta.validation.Valid;import org.springframework.data.domain.*;import org.springframework.http.*;import org.springframework.web.bind.annotation.*;import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
@RestController @RequestMapping("/api/v1/goods-receipts")
public class GoodsReceiptController {private final GoodsReceiptService service;public GoodsReceiptController(GoodsReceiptService service){this.service=service;}
 @PostMapping @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')") public ResponseEntity<GoodsReceiptResponse> create(@Valid @RequestBody GoodsReceiptRequest request){return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));}
 @PostMapping("/{id}/post") @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')") public GoodsReceiptResponse post(@PathVariable UUID id){return service.post(id);}
 @GetMapping @PreAuthorize("hasAnyRole('MANAGER','PURCHASING','WAREHOUSE','SUPER_ADMIN')") public Page<GoodsReceiptResponse> list(Pageable pageable){return service.list(pageable);}
 @GetMapping("/{id}") @PreAuthorize("hasAnyRole('MANAGER','PURCHASING','WAREHOUSE','SUPER_ADMIN')") public GoodsReceiptResponse get(@PathVariable UUID id){return service.get(id);}
}
