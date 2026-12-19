package com.distribumind.modules.analytics.application.service;

import com.distribumind.modules.analytics.presentation.dto.ManagementDashboardDtos.ForecastRequest;
import com.distribumind.modules.planning.application.service.ForecastService;
import com.distribumind.modules.planning.presentation.dto.ForecastDtos.*;
import com.distribumind.shared.exception.NotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ManagementForecastTest {
    private final ForecastService forecasts = mock(ForecastService.class);
    private final ManagementForecast dashboard = new ManagementForecast(forecasts);
    private final LocalDate end = LocalDate.of(2026,12,17);
    private final Warehouse site = new Warehouse(UUID.randomUUID(),"Test site");
    private final Product first = new Product(UUID.randomUUID(),"A","First","EA");
    private final Product second = new Product(UUID.randomUUID(),"B","Second","EA");

    @Test
    void reportsLimitedAndInsufficientWithoutTreatingUnknownAsZero() throws Exception {
        options();
        when(forecasts.forecast(any())).thenReturn(response(first, """
                {"status":"LIMITED_BASELINE","confidence":"LIMITED","total":12,
                 "inventoryPlan":{"shortage":2,"replenishment":2}}
                """),response(second,"""
                {"status":"INSUFFICIENT_DATA","confidence":"UNAVAILABLE","total":null}
                """));
        var result = dashboard.run(new ForecastRequest(site.id(), List.of(first.id(),second.id())));
        assertEquals(2,result.requested());
        assertEquals(1,result.evaluated());
        assertEquals("LIMITED",result.rows().get(0).confidence());
        assertEquals(BigDecimal.valueOf(2),result.rows().get(0).shortage());
        assertNull(result.rows().get(1).demand());
        assertNull(result.rows().get(1).replenishment());
        assertTrue(result.attention().stream().allMatch(row -> row.priority().equals("MONITOR")));
        verify(forecasts,times(2)).forecast(any());
    }

    @Test
    void stopsDependentCallsAfterOutageAndLeavesExplicitPartialCoverage() {
        options();
        when(forecasts.forecast(any())).thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE));
        var result = dashboard.run(new ForecastRequest(site.id(),List.of(first.id(),second.id())));
        assertEquals(0,result.evaluated());
        assertEquals(2,result.rows().size());
        assertTrue(result.rows().stream().allMatch(row -> "SERVICE_UNAVAILABLE".equals(row.status()) && row.demand()==null));
        verify(forecasts,times(1)).forecast(any());
    }

    @Test
    void validatesBoundsAndAuthorizedChoicesBeforeEvaluation() {
        options();
        assertThrows(IllegalArgumentException.class,() -> dashboard.run(new ForecastRequest(site.id(),
                List.of(first.id(),first.id(),first.id(),first.id()))));
        assertThrows(NotFoundException.class,() -> dashboard.run(new ForecastRequest(UUID.randomUUID(),List.of(first.id()))));
        assertThrows(NotFoundException.class,() -> dashboard.run(new ForecastRequest(site.id(),List.of(UUID.randomUUID()))));
        verify(forecasts,never()).forecast(any());
    }

    private void options() {
        when(forecasts.options()).thenReturn(new Options(List.of(first,second),List.of(site),end));
    }

    private Response response(Product product, String json) throws Exception {
        return new Response("Recorded issues",product,List.of(site),end.plusDays(1),
                new Stock(BigDecimal.TEN,BigDecimal.ZERO,BigDecimal.TEN,1,1),null,List.of(),
                new ObjectMapper().readTree(json),null,List.of(),null);
    }
}
