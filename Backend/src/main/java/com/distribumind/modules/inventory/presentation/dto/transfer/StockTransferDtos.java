package com.distribumind.modules.inventory.presentation.dto.transfer;
import jakarta.validation.Valid;import jakarta.validation.constraints.*;
import java.math.BigDecimal;import java.time.Instant;import java.util.*;
public final class StockTransferDtos {
 private StockTransferDtos(){}
 public record ItemRequest(@NotNull UUID productId,@NotNull @DecimalMin(value="0.001") @Digits(integer=13,fraction=3) BigDecimal quantity){}
 public record CreateRequest(@NotNull UUID sourceWarehouseId,@NotNull UUID destinationWarehouseId,@NotEmpty List<@Valid ItemRequest> items,@Size(max=500) String notes){}
 public record ItemResponse(UUID id,UUID productId,BigDecimal quantity){}
 public record TransferResponse(UUID id,UUID sourceWarehouseId,UUID destinationWarehouseId,String status,String notes,Instant createdAt,Instant postedAt,List<ItemResponse> items,Instant dispatchedAt,List<String> allowedActions){}
}
