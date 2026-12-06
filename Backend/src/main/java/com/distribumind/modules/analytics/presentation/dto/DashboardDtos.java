package com.distribumind.modules.analytics.presentation.dto;

import java.time.LocalDate;
import java.math.BigDecimal;

public final class DashboardDtos {
    private DashboardDtos() {}

    public record DashboardResponse(
            LocalDate from,
            LocalDate to,
            long activeProducts,
            long activeSuppliers,
            long activeCustomers,
            long activeWarehouses,
            long openPurchaseOrders,
            long lowStockItems,
            long purchaseOrdersInPeriod,
            long goodsReceiptsInPeriod,
            boolean financialMetricsAvailable,
            String limitation,
            BigDecimal invoicedSales,
            long issuedInvoicesInPeriod,
            long deliveredStopsInPeriod,
            BigDecimal onTimeDeliveryPercent
    ) {}
}
