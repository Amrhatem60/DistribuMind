package com.distribumind.modules.inventory.presentation.controller;
import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.*;import com.distribumind.modules.inventory.application.service.InventoryService;
import jakarta.validation.Valid;import org.springframework.data.domain.*;import org.springframework.http.*;import org.springframework.web.bind.annotation.*;import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
@RestController @RequestMapping("/api/v1/inventory")
public class InventoryController {private final InventoryService service;public InventoryController(InventoryService service){this.service=service;}
 @GetMapping("/balances") public List<StockBalanceResponse> balances(@RequestParam(required=false) UUID productId,@RequestParam(required=false) UUID warehouseId){return service.balances(productId,warehouseId);}
 @GetMapping("/movements") public Page<StockMovementResponse> movements(@RequestParam(required=false) UUID productId,@RequestParam(required=false) UUID warehouseId,Pageable pageable){return service.movements(productId,warehouseId,pageable);}
 @PostMapping("/adjustments")
 @PreAuthorize("hasAnyRole('WAREHOUSE','MANAGER','ADMIN')")
 public ResponseEntity<StockMovementResponse> adjust(@Valid @RequestBody AdjustmentRequest request){return ResponseEntity.status(HttpStatus.CREATED).body(service.adjust(request));}
}
