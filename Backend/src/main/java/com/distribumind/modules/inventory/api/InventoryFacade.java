package com.distribumind.modules.inventory.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface InventoryFacade {
    record StockKey(UUID warehouseId, UUID productId) {}

    void lockStock(List<StockKey> keys);

    boolean reserveStock(UUID command, UUID line, UUID productId, UUID warehouseId, BigDecimal quantity);

    boolean releaseReservation(UUID command, UUID line, UUID productId, UUID warehouseId, BigDecimal quantity);

    UUID issueForFulfilment(UUID fulfilmentId, UUID line, UUID productId, UUID warehouseId, BigDecimal quantity);

    void restockReturn(UUID returnId, UUID line, UUID productId, UUID warehouseId,
                       BigDecimal quantity, BigDecimal originalValue);
}
