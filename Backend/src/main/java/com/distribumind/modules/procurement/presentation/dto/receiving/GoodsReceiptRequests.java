package com.distribumind.modules.procurement.presentation.dto.receiving;
import jakarta.validation.Valid;import jakarta.validation.constraints.*;import java.math.BigDecimal;import java.time.LocalDate;import java.util.List;import java.util.UUID;
public final class GoodsReceiptRequests { private GoodsReceiptRequests(){}
 public record GoodsReceiptRequest(@NotNull UUID purchaseOrderId,@NotNull LocalDate receivedDate,@NotNull UUID warehouseId,@Size(max=1000) String notes,@NotEmpty List<@Valid ReceiptLineRequest> items){}
 public record ReceiptLineRequest(
         @NotNull UUID purchaseOrderItemId,
         @NotNull @DecimalMin("0.001") @Digits(integer=13,fraction=3) BigDecimal receivedQuantity,
         @DecimalMin("0") @Digits(integer=13,fraction=3) BigDecimal acceptedQuantity,
         @Size(max=240) String rejectionLocation, @Size(max=500) String rejectionEvidence
 ) {
  public ReceiptLineRequest {
   if (acceptedQuantity == null) acceptedQuantity = receivedQuantity;
  }

  public ReceiptLineRequest(UUID purchaseOrderItemId, BigDecimal receivedQuantity, BigDecimal acceptedQuantity) {
   this(purchaseOrderItemId, receivedQuantity, acceptedQuantity, null, null);
  }

  public ReceiptLineRequest(UUID purchaseOrderItemId, BigDecimal receivedQuantity) {
   this(purchaseOrderItemId, receivedQuantity, receivedQuantity, null, null);
  }
 }
}
