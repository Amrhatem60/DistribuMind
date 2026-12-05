package com.distribumind.modules.procurement.presentation.dto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
public final class PurchaseOrderRequests { private PurchaseOrderRequests(){}
 public record ItemRequest(@NotNull UUID productId,@NotNull @DecimalMin(value="0.001") @Digits(integer=13,fraction=3) BigDecimal quantity,@NotNull @DecimalMin(value="0.0001") @Digits(integer=12,fraction=4) BigDecimal unitCost){}
 public record PurchaseOrderRequest(@NotNull UUID supplierId,@NotNull LocalDate orderDate,LocalDate expectedDeliveryDate,@Size(max=1000) String notes,@NotEmpty List<@Valid ItemRequest> items){}
}
