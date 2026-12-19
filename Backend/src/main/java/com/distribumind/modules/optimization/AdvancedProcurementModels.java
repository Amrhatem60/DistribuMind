package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.distribumind.modules.planning.presentation.dto.ForecastDtos;
import static com.distribumind.modules.optimization.OptimizationModel.*;

public final class AdvancedProcurementModels {
    private AdvancedProcurementModels() {}

    public enum Discount { ALL_UNITS, INCREMENTAL }
    public record Tier(BigDecimal from, BigDecimal unitCost) {}
    public record EoqRequest(BigDecimal annualDemand, BigDecimal orderingCost, BigDecimal holdingCost,
                             BigDecimal minimum, BigDecimal multiple, BigDecimal maximum, BigDecimal storageCapacity,
                             BigDecimal orderBudget, BigDecimal safetyStock, Integer leadDays, BigDecimal baseline,
                             Discount discount, List<Tier> tiers) {}
    public record EoqCosts(BigDecimal quantity, BigDecimal purchasePerOrder, BigDecimal orderingAnnual,
                           BigDecimal holdingAnnual, BigDecimal purchaseAnnual, BigDecimal totalAnnual,
                           BigDecimal frequency) {}
    public record EoqResult(Status status, String message, BigDecimal unconstrained, EoqCosts recommended,
                            EoqCosts baseline, BigDecimal savings, BigDecimal leadTimeDemand,
                            BigDecimal reorderPoint, Map<String,BigDecimal> utilization, List<String> assumptions) {}
    public record ForecastEoqRequest(ForecastDtos.Request forecast,EoqRequest constraints) {}
    public record ForecastEoqResult(ForecastDtos.Response forecast,Instant generatedAt,EoqResult optimization) {}
    public record ForecastPeriodsRequest(ForecastDtos.Request forecast,int periodDays,PeriodRequest constraints) {}
    public record ForecastPeriodsResult(ForecastDtos.Response forecast,Instant generatedAt,PeriodResult optimization) {}

    public record Product(String name, String unit, BigDecimal demand, BigDecimal available, BigDecimal storagePerUnit) {}
    public record Offer(String supplier, String product, boolean eligible, BigDecimal unitCost, BigDecimal transportPerUnit,
                        BigDecimal fixedOrderCost, BigDecimal capacity, BigDecimal minimum, BigDecimal multiple,
                        Integer leadDays, String paymentTerms, String provenance) {}
    public record PurchaseRequest(List<Product> products, List<Offer> offers, BigDecimal budget, BigDecimal storageCapacity,
                                  Integer deadlineDays, List<BigDecimal> baseline,Integer minimumActiveSuppliers) {
        public PurchaseRequest(List<Product> products,List<Offer> offers,BigDecimal budget,BigDecimal storageCapacity,
                               Integer deadlineDays,List<BigDecimal> baseline){
            this(products,offers,budget,storageCapacity,deadlineDays,baseline,null);
        }
    }
    public record Order(String product, String supplier, String unit, BigDecimal quantity, BigDecimal purchase,
                        BigDecimal logistics, BigDecimal fixed, String provenance, Integer leadDays, String paymentTerms) {}
    public record PurchaseResult(Result solver, List<Order> orders, BigDecimal purchase, BigDecimal logistics,
                                 BigDecimal fixed, BigDecimal budgetUsed, List<String> assumptions) {}

    public record Period(String label, BigDecimal demand, BigDecimal confirmedUnreserved,
                         BigDecimal authorizedIncoming, BigDecimal purchaseCapacity) {}
    public record PeriodRequest(String unit, BigDecimal openingAvailable, List<Period> periods, int leadPeriods,
                                BigDecimal unitCost, BigDecimal holdingPerPeriod, BigDecimal orderingCost,
                                BigDecimal minimum, BigDecimal multiple, BigDecimal storageCapacity,
                                BigDecimal endingBuffer, BigDecimal budget, boolean demandIncludesCommitments,
                                List<BigDecimal> baseline) {}
    public record Schedule(String period, BigDecimal order, BigDecimal plannedArrival, BigDecimal authorizedIncoming,
                           BigDecimal effectiveDemand, BigDecimal endingInventory) {}
    public record PeriodResult(Result solver, List<Schedule> schedule, BigDecimal purchase, BigDecimal ordering,
                               BigDecimal holding, BigDecimal modeledBudget, List<String> assumptions) {}

    public record Site(String name, BigDecimal available, BigDecimal demand, BigDecimal authorizedIncoming, BigDecimal buffer) {}
    public record Lane(String source, String destination, BigDecimal cost, BigDecimal capacity) {}
    public record RebalanceRequest(String unit, boolean integer, List<Site> sites, List<Lane> lanes) {}
    public record ErpSite(UUID warehouseId, BigDecimal demand, BigDecimal incoming, BigDecimal buffer) {}
    public record ErpRebalanceRequest(UUID productId,List<ErpSite> sites,List<Lane> lanes) {}
    public record Transfer(String source, String destination, BigDecimal quantity, BigDecimal cost) {}
    public record SiteBalance(String site, BigDecimal projectedAvailable, BigDecimal remainingShortage) {}
    public record RebalanceResult(Result solver, List<Transfer> transfers, List<SiteBalance> balances,
                                  BigDecimal coveredShortage, BigDecimal remainingShortage, BigDecimal baselineShortage, List<String> assumptions) {}

    public record SupplierEvidence(UUID id, String name, BigDecimal recordedUnitCost, String source) {}
    public record StockEvidence(UUID id,String name,BigDecimal physical,BigDecimal reserved,BigDecimal available,
                                BigDecimal confirmedUnreserved,BigDecimal authorizedIncoming) {}
    public record Context(UUID productId,String sku,String name,String unit,boolean integer,
                          List<SupplierEvidence> suppliers,List<StockEvidence> stock,Instant generatedAt) {}
}
