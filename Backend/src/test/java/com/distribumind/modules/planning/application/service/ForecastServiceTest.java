package com.distribumind.modules.planning.application.service;

import com.distribumind.modules.optimization.OptimizationModel.*;
import com.distribumind.modules.optimization.OptimizationService;
import com.distribumind.modules.planning.infrastructure.persistence.repository.ForecastHistoryRepository;
import com.distribumind.modules.planning.presentation.dto.ForecastDtos.*;
import com.distribumind.shared.integration.AiServiceClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class ForecastServiceTest {
    @Test
    void sendsOnlyNumericalContextAndDelegatesEoqToExistingOptimization() throws Exception {
        var history = mock(ForecastHistoryRepository.class);
        var ai = mock(AiServiceClient.class);
        var solver = mock(OptimizationService.class);
        LocalDate today = ForecastHistoryRepository.asOf();
        var stock = new Stock(new BigDecimal("125.000"), new BigDecimal("25.000"), new BigDecimal("100.000"), 1, 1);
        var request = new Request(UUID.randomUUID(), UUID.randomUUID(), today.minusDays(90), today.minusDays(1),
                Frequency.DAILY, 7, 3, new BigDecimal("90"), new BigDecimal("100"), new BigDecimal("2"));
        var sample = new Sample(new Product(request.productId(), "TEST", "Test product", "EA"), List.of(), today, stock,
                new Quality(90, 0, 0, 0), List.of(new Observation(request.from().toString(), new BigDecimal("10"))),
                List.of(), null);
        when(history.sample(request, today)).thenReturn(sample);
        when(ai.forecast(argThat(payload -> payload instanceof Map<?, ?> map && map.size() == 8
                && map.get("observations").equals(sample.observations()) && map.get("available").equals(stock.available())
                && !map.containsKey("productId") && !map.containsKey("warehouseId"))))
                .thenReturn(Optional.of(new ObjectMapper().readTree("""
                         {"methodVersion":"1.0","status":"FORECAST","history":[],"forecast":[],
                          "models":[],"usableBuckets":90,"total":70}
                        """)));
        var eoq = new Eoq(new BigDecimal("3650.000000"), request.orderingCost(), request.holdingCost(), false, null);
        when(solver.solveEoq(eoq, "EA", "EGP")).thenReturn(new Result(Status.OPTIMAL, "Optimal", BigDecimal.TEN,
                List.of(new Assignment("Order quantity", BigDecimal.TEN, null, null)), List.of(), null, List.of(), List.of()));

        var response = new ForecastService(history, ai, solver).forecast(request);

        assertEquals(new BigDecimal("3650.000000"), response.eoq().annualizedDemand());
        assertEquals(BigDecimal.TEN, response.eoq().orderQuantity());
        verify(solver).solveEoq(eoq, "EA", "EGP");
    }

    @Test
    void rejectsCurrentDateAndUnpairedAssumptions() {
        var today = LocalDate.of(2026, 12, 17);
        var product = UUID.randomUUID();
        var future = new Request(product, null, today.minusDays(7), today, Frequency.DAILY, 7,
                null, null, null, null);
        var missingCost = new Request(product, null, today.minusDays(7), today.minusDays(1), Frequency.DAILY, 7,
                null, null, BigDecimal.TEN, null);

        assertThrows(IllegalArgumentException.class, () -> ForecastService.validate(future, today));
        assertThrows(IllegalArgumentException.class, () -> ForecastService.validate(missingCost, today));
    }
}

