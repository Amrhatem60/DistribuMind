package com.distribumind.modules.planning.presentation.controller;

import com.distribumind.modules.planning.presentation.dto.PlanningDtos.*;
import com.distribumind.modules.planning.application.service.PlanningService;
import com.distribumind.shared.integration.AiServiceClient;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.LinkedHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/inventory")
public class PlanningController {
    private static final int INSIGHT_ROW_LIMIT = 40;
    private final PlanningService service;
    private final AiServiceClient aiService;
    public PlanningController(PlanningService service, AiServiceClient aiService) {
        this.service = service;
        this.aiService = aiService;
    }

    @PutMapping("/reorder-levels")
    @PreAuthorize("hasAnyRole('WAREHOUSE','MANAGER','SUPER_ADMIN')")
    public ReorderLevelResponse saveReorderLevel(@jakarta.validation.Valid @RequestBody ReorderLevelRequest request) { return service.saveReorderLevel(request); }

    @GetMapping("/reorder-levels")
    @PreAuthorize("hasAnyRole('WAREHOUSE','MANAGER','PURCHASING','SUPER_ADMIN')")
    public List<ReorderLevelResponse> reorderLevels(@RequestParam(required=false) UUID productId,
                                                    @RequestParam(required=false) UUID warehouseId) {
        return service.getReorderLevels(productId, warehouseId);
    }

    @GetMapping("/alerts/low-stock")
    @PreAuthorize("hasAnyRole('WAREHOUSE','MANAGER','PURCHASING','SUPER_ADMIN')")
    public List<ReorderLevelResponse> lowStockAlerts(@RequestParam(required=false) UUID warehouseId) {
        return service.lowStockAlerts(warehouseId);
    }

    @GetMapping("/demand-plan")
    @PreAuthorize("hasAnyRole('MANAGER','PURCHASING','SUPER_ADMIN')")
    public List<DemandPlanRow> demandPlan(
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam int coverageDays,
            @RequestParam(required=false) UUID warehouseId) {
        return service.demandPlan(from,to,coverageDays,warehouseId);
    }

    @GetMapping("/demand-plan/insights")
    @PreAuthorize("hasAnyRole('MANAGER','PURCHASING','SUPER_ADMIN')")
    public ExplanationResponse demandPlanInsights(
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam int coverageDays,
            @RequestParam(required=false) UUID warehouseId) {
        List<DemandPlanRow> rows = service.demandPlan(from,to,coverageDays,warehouseId,INSIGHT_ROW_LIMIT+1);
        if (rows.isEmpty()) {
            return new ExplanationResponse("There are no issue-out or invoiced demand records for this selection.", "local", false);
        }
        List<Map<String, Object>> safeRows = rows.stream().limit(INSIGHT_ROW_LIMIT).map(row -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("productName", row.productName());
            item.put("warehouseName", row.warehouseName());
            item.put("totalDemand", row.totalDemand());
            item.put("averageDailyDemand", row.averageDailyDemand());
            item.put("onHand", row.onHand());
            item.put("suggestedReplenishment", row.suggestedReplenishment());
            item.put("demandSource", row.demandSource());
            item.put("actualInvoicedUnits", row.actualInvoicedUnits());
            return item;
        }).toList();
        Map<String, Object> businessData = Map.of(
                "from", from.toString(),
                "to", to.toString(),
                "coverageDays", coverageDays,
                "rows", safeRows);
        var explanation = aiService.demandResult(businessData)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Demand insights are temporarily unavailable."));
        return new ExplanationResponse(explanation.explanation(), explanation.source(), rows.size()>INSIGHT_ROW_LIMIT);
    }

    public record ExplanationResponse(String explanation, String source, boolean truncated) {}
}
