package com.distribumind.modules.analytics.presentation.controller;

import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.distribumind.modules.analytics.application.service.DashboardService;
import com.distribumind.modules.analytics.application.service.WorkspaceAnalytics;
import com.distribumind.modules.analytics.presentation.dto.DashboardDtos.DashboardResponse;
import com.distribumind.shared.integration.AiServiceClient;

@RestController
@RequestMapping("/api/v1/analytics")
public class DashboardController {
    private final DashboardService service;
    private final AiServiceClient aiService;
    private final WorkspaceAnalytics analytics;

    public DashboardController(DashboardService service, AiServiceClient aiService, WorkspaceAnalytics analytics) {
        this.service = service;
        this.aiService = aiService;
        this.analytics = analytics;
    }

    @GetMapping("/workspace")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SUPER_ADMIN')")
    public WorkspaceAnalytics.Report workspace(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return analytics.report(from, to);
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SUPER_ADMIN')")
    public DashboardResponse dashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID warehouseId) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.with(TemporalAdjusters.firstDayOfMonth()) : from;
        return service.summarize(start, end, warehouseId);
    }

    @GetMapping("/dashboard/summary")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SUPER_ADMIN')")
    public ExplanationResponse summarizeDashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID warehouseId) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.with(TemporalAdjusters.firstDayOfMonth()) : from;
        DashboardResponse result = service.summarize(start, end, warehouseId);
        List<Map<String, Object>> metrics = new java.util.ArrayList<>();
        addMetric(metrics, "Active products", result.activeProducts(), "count");
        addMetric(metrics, "Active suppliers", result.activeSuppliers(), "count");
        addMetric(metrics, "Active customers", result.activeCustomers(), "count");
        addMetric(metrics, "Active warehouses", result.activeWarehouses(), "count");
        addMetric(metrics, "Open purchase orders", result.openPurchaseOrders(), "count");
        addMetric(metrics, "Low stock items", result.lowStockItems(), "count");
        addMetric(metrics, "Purchase orders created in period", result.purchaseOrdersInPeriod(), "count");
        addMetric(metrics, "Goods receipts in period", result.goodsReceiptsInPeriod(), "count");
        addMetric(metrics, "Issued invoices in period", result.issuedInvoicesInPeriod(), "count");
        addMetric(metrics, "Invoiced sales before return credits", result.invoicedSales(), "EGP");
        addMetric(metrics, "Delivered stops in completed plans", result.deliveredStopsInPeriod(), "count");
        if (result.onTimeDeliveryPercent() != null) {
            addMetric(metrics, "On-time deliveries in completed plans", result.onTimeDeliveryPercent(), "percent");
        }
        Map<String, Object> period = Map.of("from", start.toString(), "to", end.toString());
        Map<String, Object> businessData = new LinkedHashMap<>();
        businessData.put("period", period);
        businessData.put("metrics", metrics);
        businessData.put("limitations", List.of(
                result.limitation(),
                "On-time delivery compares delivery date in Egypt with planned date. Gross profitability is shown separately."));
        var response = aiService.kpiResult(businessData)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Dashboard summary is temporarily unavailable."));
        return new ExplanationResponse(response.explanation(), response.source());
    }

    private static void addMetric(List<Map<String, Object>> metrics, String name, Number value, String unit) {
        metrics.add(Map.of("name", name, "value", value, "unit", unit));
    }

    public record ExplanationResponse(String explanation, String source) {}
}
