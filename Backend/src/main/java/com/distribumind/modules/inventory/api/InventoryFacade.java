package com.distribumind.modules.inventory.api;

import java.math.BigDecimal;
import java.util.UUID;

public interface InventoryFacade {
    boolean reserveStock(UUID productId, UUID warehouseId, BigDecimal quantity);

    void releaseReservation(UUID productId, UUID warehouseId, BigDecimal quantity);

    BigDecimal issueForFulfilment(UUID fulfilmentId, UUID productId, UUID warehouseId, BigDecimal quantity);

    void restockReturn(UUID returnId, UUID productId, UUID warehouseId, BigDecimal quantity, BigDecimal originalCost);
}
