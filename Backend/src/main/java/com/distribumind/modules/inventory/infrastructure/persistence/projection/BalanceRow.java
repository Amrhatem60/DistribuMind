// package com.distribumind.modules.inventory.infrastructure.persistence.projection;
// import jakarta.persistence.*;import java.util.UUID;
// @Entity @Table(name="stock_balances") class BalanceRow { @Id UUID id; protected BalanceRow(){} }



package com.distribumind.modules.inventory.infrastructure.persistence.projection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "stock_balances")
public class BalanceRow {

    @Id
    private UUID id;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(nullable = false, precision = 16, scale = 3)
    private BigDecimal quantity;

    @Column(name = "reserved_qty", nullable = false, precision = 16, scale = 3)
    private BigDecimal reservedQuantity;

    @Column(name = "avg_cost", nullable = false, precision = 14, scale = 4)
    private BigDecimal averageCost;

    @Column(name = "avg_cost_known", nullable = false)
    private boolean averageCostKnown;

    @Version
    @Column(nullable = false)
    private long version;

    protected BalanceRow() {
    }
}