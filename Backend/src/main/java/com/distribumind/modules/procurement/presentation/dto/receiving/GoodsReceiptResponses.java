package com.distribumind.modules.procurement.presentation.dto.receiving;
import java.math.BigDecimal;import java.time.*;import java.util.*;
public final class GoodsReceiptResponses {private GoodsReceiptResponses(){}
 public record GoodsReceiptResponse(UUID id,String receiptNumber,UUID purchaseOrderId,String poNumber,LocalDate receivedDate,UUID warehouseId,String notes,String status,List<ReceiptLineResponse> items,Instant createdAt){}
 public record ReceiptLineResponse(UUID id,UUID purchaseOrderItemId,UUID productId,String productName,String sku,BigDecimal orderedQuantity,BigDecimal previouslyReceived,BigDecimal receivedQuantity,BigDecimal remainingAfterThisReceipt,BigDecimal acceptedQuantity,
     com.distribumind.modules.procurement.application.service.ReceivingPlanService.ReceiptTotals receiptTotals){}
}
