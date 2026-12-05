// package com.distribumind.modules.inventory.infrastructure.persistence.projection;
// import jakarta.persistence.*;import java.util.UUID;
// @Entity @Table(name="stock_balances") class BalanceRow { @Id UUID id; protected BalanceRow(){} }



package com.distribumind.modules.inventory.infrastructure.persistence.projection;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "stock_balances")
public class BalanceRow {

    @Id
    private UUID id;

    protected BalanceRow() {
    }
}