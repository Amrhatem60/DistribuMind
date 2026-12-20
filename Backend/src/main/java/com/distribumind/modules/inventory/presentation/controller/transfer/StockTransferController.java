package com.distribumind.modules.inventory.presentation.controller.transfer;
import com.distribumind.modules.inventory.presentation.dto.transfer.StockTransferDtos.*;
import com.distribumind.modules.inventory.application.service.transfer.StockTransferService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;import org.springframework.web.bind.annotation.*;
import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
@RestController @RequestMapping("/api/v1/inventory/transfers")
public class StockTransferController {
 private final StockTransferService service; public StockTransferController(StockTransferService service){this.service=service;}
 @PostMapping @ResponseStatus(HttpStatus.CREATED)
 @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
 public TransferResponse create(@Valid @RequestBody CreateRequest request){return service.create(request);}
 @GetMapping @PreAuthorize("hasAnyRole('MANAGER','WAREHOUSE','FINANCE','SUPER_ADMIN')") public List<TransferResponse> list(){return service.list();}
 @GetMapping("/{id}") @PreAuthorize("hasAnyRole('MANAGER','WAREHOUSE','FINANCE','SUPER_ADMIN')") public TransferResponse get(@PathVariable UUID id){return service.get(id);}
 @PostMapping("/{id}/post") @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')") public TransferResponse post(@PathVariable UUID id){return service.post(id);}
 @PostMapping("/{id}/dispatch") @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
 public TransferResponse dispatch(@PathVariable UUID id){return service.dispatch(id);}
 @PostMapping("/{id}/receive") @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
 public TransferResponse receive(@PathVariable UUID id){return service.receive(id);}
 @PostMapping("/{id}/cancel") @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')") public TransferResponse cancel(@PathVariable UUID id){return service.cancel(id);}
 @PostMapping("/{id}/commands/{action}") @PreAuthorize("hasAnyRole('WAREHOUSE','FINANCE','SUPER_ADMIN')")
 public TransferResponse command(@PathVariable UUID id, @PathVariable Action action, @Valid @RequestBody Command command) {
  return service.command(id,action,command);
 }
}
