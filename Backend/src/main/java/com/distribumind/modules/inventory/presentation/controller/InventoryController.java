package com.distribumind.modules.inventory.presentation.controller;
import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.*;import com.distribumind.modules.inventory.application.service.InventoryService;
import com.distribumind.modules.inventory.application.service.InventoryOpeningService;
import jakarta.validation.Valid;import org.springframework.data.domain.*;import org.springframework.http.*;import org.springframework.web.bind.annotation.*;import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
@RestController @RequestMapping("/api/v1/inventory")
public class InventoryController {private final InventoryService service;
 private final com.distribumind.modules.inventory.application.service.AdjustmentReviewService reviews;
 private final InventoryOpeningService openings;
 public InventoryController(InventoryService service,com.distribumind.modules.inventory.application.service.AdjustmentReviewService reviews,
                            InventoryOpeningService openings){this.service=service;this.reviews=reviews;this.openings=openings;}
 @GetMapping("/balances") @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PURCHASING','WAREHOUSE','SALES_REP','FINANCE','SUPER_ADMIN')") public List<?> balances(@RequestParam(required=false) UUID productId,@RequestParam(required=false) UUID warehouseId){
  return isSalesRepOnly() ? service.salesAvailability(productId,warehouseId) : service.balances(productId,warehouseId);
 }
 @GetMapping("/movements") @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE','SUPER_ADMIN')") public Page<StockMovementResponse> movements(@RequestParam(required=false) UUID productId,@RequestParam(required=false) UUID warehouseId,Pageable pageable){return service.movements(productId,warehouseId,pageable);}
 @PostMapping("/adjustments")
 @ResponseStatus(HttpStatus.CREATED)
 @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
 public UUID requestAdjustment(@Valid @RequestBody AdjustmentRequest request){return reviews.request(request);}
 @GetMapping("/adjustments")
 @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
 public List<com.distribumind.modules.inventory.application.service.AdjustmentReviewService.Pending> adjustments(){return reviews.pending();}
 @PostMapping("/adjustments/{id}/approve")
 @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
 public StockMovementResponse approveAdjustment(@PathVariable UUID id){return reviews.approve(id);}
 @PostMapping("/openings")
 @ResponseStatus(HttpStatus.CREATED)
 @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
 public UUID requestOpening(@Valid @RequestBody InventoryOpeningService.Evidence evidence) {
  return openings.request(evidence);
 }
 @PostMapping("/openings/{id}/approve")
 @ResponseStatus(HttpStatus.NO_CONTENT)
 @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
 public void approveOpening(@PathVariable UUID id) {openings.approve(id);}
 private boolean isSalesRepOnly(){
  Authentication authentication=SecurityContextHolder.getContext().getAuthentication();
  if(authentication==null||!authentication.isAuthenticated())return false;
  Set<String> authorities=authentication.getAuthorities().stream()
          .map(authority->authority.getAuthority()).collect(java.util.stream.Collectors.toSet());
  return authorities.contains("ROLE_SALES_REP")&&authorities.stream().noneMatch(Set.of(
          "ROLE_ADMIN","ROLE_MANAGER","ROLE_PURCHASING","ROLE_WAREHOUSE","ROLE_FINANCE","ROLE_SUPER_ADMIN")::contains);
 }
}
