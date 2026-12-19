package com.distribumind.modules.analytics.presentation.dto;

import com.distribumind.modules.analytics.application.service.SalesIntelligence.Trend;
import com.distribumind.modules.delivery.infrastructure.persistence.DeliveryPlanRepository.DashboardCounts;
import com.distribumind.modules.sales.infrastructure.persistence.SalesOrderRepository.Commitment;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ManagementDashboardDtos {
    private ManagementDashboardDtos() {}

    public record Site(UUID id, String name) {}
    public record Recommendation(String priority, String title, String reason, Number value, String unit,
                                 String basis, String destination) {}
    public record Ranking(String name, BigDecimal invoiced, BigDecimal contribution) {}
    public record Sales(BigDecimal net, BigDecimal growth, BigDecimal contribution, BigDecimal margin, long missingCost,
                        LocalDate previousFrom, LocalDate previousTo, BigDecimal previousNet,
                        List<Trend> trend, List<Ranking> products, List<Ranking> customers, boolean unattributedProducts) {}
    public record Receivables(BigDecimal outstanding, BigDecimal overdue, Map<String, BigDecimal> aging,
                              BigDecimal received, BigDecimal allocated, BigDecimal unapplied) {}
    public record Quantities(String unit, BigDecimal physical, BigDecimal reserved, BigDecimal available) {}
    public record StockAlert(String sku, String product, String warehouse, String status, String unit, BigDecimal available) {}
    public record Transit(String unit, BigDecimal quantity, BigDecimal heldWithinTransit) {}
    public record Stock(Map<String, Long> health, List<StockAlert> alerts, List<Quantities> quantities,
                        BigDecimal knownValue, Long missingValue, List<Transit> transit, Long unvaluedTransit) {}
    public record Authority(String unit, BigDecimal authorized, BigDecimal physicallyReceived, BigDecimal remaining) {}
    public record Procurement(long openOrders, Long postedReceipts, List<Authority> authority) {}
    public record Scenario(String name, String model, Instant calculatedAt, String measure, BigDecimal alternative, String unit) {}
    public record Report(LocalDate from, LocalDate to, LocalDate asOf, Instant generatedAt, Site selectedSite,
                         List<Site> sites, Sales sales, Receivables receivables, Stock stock, Long openSalesOrders,
                         List<Commitment> salesCommitments,
                         Procurement procurement, DashboardCounts delivery, List<Scenario> scenarios,
                         List<Recommendation> attention, boolean forecast, boolean assistant, String assistantQuestion) {}

    public record ForecastRequest(UUID warehouseId, List<UUID> productIds) {}
    public record ForecastRow(UUID productId, String product, String unit, String status, String confidence, String model,
                              BigDecimal demand, BigDecimal available, BigDecimal coverage, BigDecimal coverageAtLeast,
                              BigDecimal shortage, BigDecimal replenishment, BigDecimal remaining,
                              List<String> limitations) {}
    public record ForecastReport(Site warehouse, LocalDate historyFrom, LocalDate historyTo, LocalDate forecastFrom,
                                 LocalDate forecastTo, Instant generatedAt, int requested, int evaluated,
                                 List<ForecastRow> rows, List<Recommendation> attention) {}
}
