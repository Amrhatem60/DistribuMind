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
 @PreAuthorize("hasAnyRole('WAREHOUSE','MANAGER','ADMIN')")
 public TransferResponse create(@Valid @RequestBody CreateRequest request){return service.create(request);}
 @GetMapping public List<TransferResponse> list(){return service.list();}
 @GetMapping("/{id}") public TransferResponse get(@PathVariable UUID id){return service.get(id);}
 @PostMapping("/{id}/post") @PreAuthorize("hasAnyRole('WAREHOUSE','MANAGER','ADMIN')") public TransferResponse post(@PathVariable UUID id){return service.post(id);}
 @PostMapping("/{id}/cancel") @PreAuthorize("hasAnyRole('WAREHOUSE','MANAGER','ADMIN')") public TransferResponse cancel(@PathVariable UUID id){return service.cancel(id);}
}
