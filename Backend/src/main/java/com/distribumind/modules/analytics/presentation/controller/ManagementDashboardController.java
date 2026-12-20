package com.distribumind.modules.analytics.presentation.controller;

import com.distribumind.modules.analytics.application.service.ManagementDashboard;
import com.distribumind.modules.analytics.application.service.ManagementForecast;
import com.distribumind.modules.analytics.presentation.dto.ManagementDashboardDtos.*;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/analytics/management")
public class ManagementDashboardController {
    private final ManagementDashboard dashboard;
    private final ManagementForecast forecasting;

    public ManagementDashboardController(ManagementDashboard dashboard, ManagementForecast forecasting) {
        this.dashboard = dashboard;
        this.forecasting = forecasting;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN','ADMIN','FINANCE','PURCHASING','SALES_REP','WAREHOUSE')")
    public Report overview(@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
                           @RequestParam(required=false) UUID warehouseId) {
        return dashboard.report(from,to,warehouseId);
    }

    @PostMapping("/forecast")
    @PreAuthorize("hasAnyRole('MANAGER','PURCHASING','SUPER_ADMIN')")
    public ForecastReport forecast(@RequestBody ForecastRequest input) { return forecasting.run(input); }
}
