package com.distribumind.modules.sales.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface SalesBilling {
    BillingOrder read(UUID orderId, boolean lock);
    boolean delivered(UUID fulfilment);
    void lockItems(UUID orderId);

    void applyInvoicedQuantity(UUID orderItemId, BigDecimal delta);
    void markReturned(UUID orderItemId, BigDecimal quantity);

    record BillingOrder(UUID customerId, Integer termsDays, List<BillableLine> items) {}
    record BillableLine(UUID id, UUID fulfilmentId, UUID orderItemId, UUID productId, BigDecimal quantity,
                        BigDecimal previousQuantity, BigDecimal orderedQuantity, BigDecimal unitPrice,
                        BigDecimal orderLineNet, BigDecimal orderLineDiscount, BigDecimal unitCost,
                        BigDecimal capturedValue) {}
}
