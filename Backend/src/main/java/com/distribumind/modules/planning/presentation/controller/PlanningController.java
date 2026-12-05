package com.distribumind.modules.planning.presentation.controller;

import com.distribumind.modules.planning.presentation.dto.PlanningDtos.*;
import com.distribumind.modules.planning.application.service.PlanningService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory")
public class PlanningController {
    private final PlanningService service;
    public PlanningController(PlanningService service) { this.service = service; }

    @PutMapping("/reorder-levels")
    public ReorderLevelResponse saveReorderLevel(@RequestBody ReorderLevelRequest request) { return service.saveReorderLevel(request); }

    @GetMapping("/reorder-levels")
    public List<ReorderLevelResponse> reorderLevels(@RequestParam(required=false) UUID productId,
                                                    @RequestParam(required=false) UUID warehouseId) {
        return service.getReorderLevels(productId, warehouseId);
    }

    @GetMapping("/alerts/low-stock")
    public List<ReorderLevelResponse> lowStockAlerts(@RequestParam(required=false) UUID warehouseId) {
        return service.lowStockAlerts(warehouseId);
    }

    @GetMapping("/demand-plan")
    public List<DemandPlanRow> demandPlan(
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam int coverageDays,
            @RequestParam(required=false) UUID warehouseId) {
        return service.demandPlan(from,to,coverageDays,warehouseId);
    }
}
