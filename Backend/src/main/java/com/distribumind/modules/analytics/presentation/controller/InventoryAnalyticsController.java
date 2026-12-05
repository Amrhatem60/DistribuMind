// package com.distribumind.modules.analytics.presentation.controller;
// import com.distribumind.modules.analytics.presentation.dto.InventoryAnalyticsDtos.*;
// import com.distribumind.modules.analytics.application.service.InventoryAnalyticsService;
// import org.springframework.format.annotation.DateTimeFormat;
// import org.springframework.web.bind.annotation.*;
// import java.time.LocalDate;
// import java.util.*;
// @RestController
// @RequestMapping("/api/v1/analytics/inventory")
// public class InventoryAnalyticsController {
//  private final InventoryAnalyticsService service;
//  public InventoryAnalyticsController(InventoryAnalyticsService service){this.service=service;}
//  @GetMapping("/turnover") public TurnoverMetric turnover(@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){return service.inventoryTurnover(from,to);}
//  @GetMapping("/stockout-frequency") public List<StockoutFrequencyRow> stockoutFrequency(@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,@RequestParam(required=false) UUID warehouseId){return service.stockoutFrequency(from,to,warehouseId);}
//  @GetMapping("/forecast-vs-actual") public List<ForecastActualRow> forecastVsActual(@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,@RequestParam(required=false) UUID warehouseId){return service.forecastVsActual(from,to,warehouseId);}
// }








package com.distribumind.modules.analytics.presentation.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.distribumind.modules.analytics.application.service.InventoryAnalyticsService;
import com.distribumind.modules.analytics.presentation.dto.InventoryAnalyticsDtos.*;
import com.distribumind.modules.analytics.presentation.dto.InventoryAnalyticsDtos.ForecastActualRow;
import com.distribumind.modules.analytics.presentation.dto.InventoryAnalyticsDtos.StockoutFrequencyRow;
import com.distribumind.modules.analytics.presentation.dto.InventoryAnalyticsDtos.TurnoverMetric;

@RestController
@RequestMapping("/api/v1/analytics/inventory")
public class InventoryAnalyticsController {

    private final InventoryAnalyticsService service;

    public InventoryAnalyticsController(
            InventoryAnalyticsService service
    ) {
        this.service = service;
    }

    /**
     * Returns inventory turnover availability and calculation status.
     */
    @GetMapping("/turnover")
    public TurnoverMetric turnover(

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to

    ) {
        return service.inventoryTurnover(from, to);
    }

    /**
     * Returns inferred stock depletion frequency.
     */
    @GetMapping("/stockout-frequency")
    public List<StockoutFrequencyRow> stockoutFrequency(

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to,

            @RequestParam(required = false)
            UUID warehouseId

    ) {
        return service.stockoutFrequency(from, to, warehouseId);
    }

    /**
     * Compares historical baseline demand with actual demand.
     */
    @GetMapping("/forecast-vs-actual")
    public List<ForecastActualRow> forecastVsActual(

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to,

            @RequestParam(required = false)
            UUID warehouseId

    ) {
        return service.forecastVsActual(from, to, warehouseId);
    }
}
