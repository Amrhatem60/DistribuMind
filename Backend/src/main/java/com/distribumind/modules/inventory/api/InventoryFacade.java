package com.distribumind.modules.inventory.api;

import java.math.BigDecimal;
import java.util.UUID;

public interface InventoryFacade {
    boolean reserveStock(UUID productId, UUID warehouseId, BigDecimal quantity);

    void releaseReservation(UUID productId, UUID warehouseId, BigDecimal quantity);
}
