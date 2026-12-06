package com.distribumind.modules.procurement.domain.model;
public enum PurchaseOrderStatus {
    DRAFT, SUBMITTED, APPROVED, PARTIALLY_RECEIVED, RECEIVED, CANCELLED, CLOSED;

    public boolean allowsReceiving() {
        return this == APPROVED || this == PARTIALLY_RECEIVED;
    }
}
