package com.distribumind.modules.procurement.presentation.dto;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
public final class PurchaseOrderResponses { private PurchaseOrderResponses(){}
 public record ItemResponse(UUID id,UUID productId,String productName,String sku,BigDecimal quantity,BigDecimal unitCost,BigDecimal lineTotal,BigDecimal outstandingQuantity,com.distribumind.modules.procurement.application.service.ReceivingPlanService.ReceiptTotals receiptTotals){}
 public record PurchaseOrderResponse(UUID id,String poNumber,UUID supplierId,String supplierName,LocalDate orderDate,LocalDate expectedDeliveryDate,String notes,String status,BigDecimal subtotal,List<ItemResponse> items,Instant createdAt,Instant updatedAt){}
}
