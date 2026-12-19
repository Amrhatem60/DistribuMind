package com.distribumind.modules.analytics.application.service;

import com.distribumind.modules.analytics.presentation.dto.ManagementDashboardDtos.*;
import com.distribumind.modules.planning.application.service.ForecastService;
import com.distribumind.modules.planning.presentation.dto.ForecastDtos;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ManagementForecast {
    private final ForecastService forecasts;
    private final Semaphore slots = new Semaphore(1);

    public ManagementForecast(ForecastService forecasts) { this.forecasts = forecasts; }

    public ForecastReport run(ForecastRequest input) {
        if (input == null || input.warehouseId() == null || input.productIds() == null || input.productIds().isEmpty()
                || input.productIds().size()>3 || input.productIds().stream().anyMatch(Objects::isNull)
                || new HashSet<>(input.productIds()).size()!=input.productIds().size()) {
            throw new IllegalArgumentException("Choose one warehouse and up to three distinct products.");
        }
        if (!slots.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"A dashboard forecast refresh is in progress.");
        }
        try {
            var options = forecasts.options();
            var warehouse = options.warehouses().stream().filter(row -> row.id().equals(input.warehouseId()))
                    .findFirst().orElseThrow(WarehouseAccess::missing);
            var products = input.productIds().stream().map(id -> options.products().stream()
                    .filter(row -> row.id().equals(id)).findFirst().orElseThrow(WarehouseAccess::missing)).toList();
            var to = options.latestHistoryDate();
            var from = to.minusDays(89);
            var start = System.nanoTime();
            var rows = new ArrayList<ForecastRow>();
            var attention = new ArrayList<Recommendation>();
            int evaluated = 0;
            boolean serviceUnavailable = false;
            var basis = "30-day advisory forecast · " + to.plusDays(1) + " to " + to.plusDays(30)
                    + " · " + warehouse.name();
            for (var product : products) {
                ForecastRow row;
                if (serviceUnavailable || System.nanoTime()-start >= Duration.ofSeconds(12).toNanos()) {
                    row = skipped(product, serviceUnavailable ? "SERVICE_UNAVAILABLE" : "DEFERRED",
                            serviceUnavailable ? "Forecast service is temporarily unavailable." : "Refresh this product separately for a result.");
                } else {
                    try {
                        row = forecast(product,warehouse,from,to);
                        if (row.demand()!=null) evaluated++;
                    } catch (ResponseStatusException error) {
                        if (error.getStatusCode().value()!=503) throw error;
                        serviceUnavailable = true;
                        row = skipped(product,"SERVICE_UNAVAILABLE","Forecast service is temporarily unavailable.");
                    }
                }
                rows.add(row);
                if (row.shortage()!=null && row.shortage().signum()>0 && !"LIMITED".equals(row.confidence())) {
                    attention.add(new Recommendation("REVIEW","Check forecast stock coverage for " + row.product(),
                            "The recorded-issues estimate exceeds available stock. Reservations are already excluded from availability.",
                            row.shortage(),row.unit(),basis,"/demand-planning"));
                } else if (row.demand()==null || "LIMITED".equals(row.confidence())) {
                    attention.add(new Recommendation("MONITOR","Review forecast evidence for " + row.product(),
                            "History, model evaluation or service availability limits this forecast. Check current stock and open commitments.",
                            null,null,basis,"/demand-planning"));
                }
            }
            return new ForecastReport(new Site(warehouse.id(),warehouse.name()),from,to,to.plusDays(1),to.plusDays(30),
                    Instant.now(),products.size(),evaluated,rows,attention);
        } finally {
            slots.release();
        }
    }

    private ForecastRow forecast(ForecastDtos.Product product, ForecastDtos.Warehouse warehouse, LocalDate from, LocalDate to) {
        var forecast = forecasts.forecast(new ForecastDtos.Request(product.id(),warehouse.id(),from,to,
                ForecastDtos.Frequency.DAILY,30,null,null,null,null));
        var result = forecast.result();
        var plan = result.path("inventoryPlan");
        var notes = new ArrayList<>(forecast.limitations());
        result.path("confidenceReasons").forEach(reason -> notes.add(reason.asText()));
        return new ForecastRow(product.id(),product.name(),product.unit(),result.path("status").asText(),
                result.path("confidence").asText(null),result.path("selectedModel").asText(null), number(result,"total"),
                forecast.inventory().available(),number(plan,"stockCoverageDays"),number(plan,"coverageAtLeastDays"),
                number(plan,"shortage"),number(plan,"replenishment"),number(plan,"remainingAfterHorizon"),notes);
    }

    private static ForecastRow skipped(ForecastDtos.Product product, String status, String reason) {
        return new ForecastRow(product.id(),product.name(),product.unit(),status,null,null,null,null,null,null,
                null,null,null,List.of(reason));
    }

    private static BigDecimal number(JsonNode row, String key) {
        var value = row.path(key);
        return value.isNumber() ? value.decimalValue() : null;
    }
}
