package com.distribumind.modules.inventory.presentation.controller;
import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.*;import com.distribumind.modules.inventory.application.service.InventoryService;
import jakarta.validation.Valid;import org.springframework.data.domain.*;import org.springframework.http.*;import org.springframework.web.bind.annotation.*;import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
@RestController @RequestMapping("/api/v1/inventory")
public class InventoryController {private final InventoryService service;public InventoryController(InventoryService service){this.service=service;}
 @GetMapping("/balances") @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PURCHASING','WAREHOUSE','SALES_REP','FINANCE')") public List<StockBalanceResponse> balances(@RequestParam(required=false) UUID productId,@RequestParam(required=false) UUID warehouseId){
  List<StockBalanceResponse> balances=service.balances(productId,warehouseId);
  if(!isSalesRepOnly())return balances;
  return balances.stream().map(balance->new StockBalanceResponse(
          balance.productId(),balance.warehouseId(),balance.quantity(),
          balance.reservedQuantity(),balance.availableQuantity(),null,false)).toList();
 }
 @GetMapping("/movements") @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE')") public Page<StockMovementResponse> movements(@RequestParam(required=false) UUID productId,@RequestParam(required=false) UUID warehouseId,Pageable pageable){return service.movements(productId,warehouseId,pageable);}
 @PostMapping("/adjustments")
 @PreAuthorize("hasAnyRole('WAREHOUSE','MANAGER')")
 public ResponseEntity<StockMovementResponse> adjust(@Valid @RequestBody AdjustmentRequest request){return ResponseEntity.status(HttpStatus.CREATED).body(service.adjust(request));}
 private boolean isSalesRepOnly(){
  Authentication authentication=SecurityContextHolder.getContext().getAuthentication();
  if(authentication==null||!authentication.isAuthenticated())return false;
  Set<String> authorities=authentication.getAuthorities().stream()
          .map(authority->authority.getAuthority()).collect(java.util.stream.Collectors.toSet());
  return authorities.contains("ROLE_SALES_REP")&&authorities.stream().noneMatch(Set.of(
          "ROLE_ADMIN","ROLE_MANAGER","ROLE_PURCHASING","ROLE_WAREHOUSE","ROLE_FINANCE")::contains);
 }
}
