package com.distribumind.modules.planning.application.service;

import com.distribumind.modules.optimization.OptimizationModel.*;
import com.distribumind.modules.optimization.OptimizationService;
import com.distribumind.modules.planning.infrastructure.persistence.repository.ForecastHistoryRepository;
import com.distribumind.modules.planning.presentation.dto.ForecastDtos.*;
import com.distribumind.shared.integration.AiServiceClient;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ForecastService {
    private final ForecastHistoryRepository history;
    private final AiServiceClient ai;
    private final OptimizationService optimization;

    public ForecastService(ForecastHistoryRepository history, AiServiceClient ai, OptimizationService optimization) {
        this.history = history;
        this.ai = ai;
        this.optimization = optimization;
    }

    public Options options() {
        return history.options();
    }

    public Response forecast(Request request) {
        LocalDate today = ForecastHistoryRepository.asOf();
        validate(request, today);
        Sample sample = history.sample(request, today);
        boolean current = request.to().equals(today.minusDays(1));
        var payload = new LinkedHashMap<String, Object>();
        payload.put("observations", sample.observations());
        payload.put("frequency", request.frequency());
        payload.put("horizon", request.horizon());
        payload.put("available", current ? sample.inventory().available() : null);
        payload.put("stockoutDays", sample.quality().depletionDays());
        payload.put("stockoutEvidenceComplete", sample.quality().depletionUnknownDays() == 0);
        payload.put("leadTimeDays", request.leadTimeDays());
        payload.put("serviceLevel", request.serviceLevel());
        JsonNode result = ai.forecast(payload).filter(ForecastService::validResult)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Forecasting service unavailable. Try again later."));
        var limitations = new ArrayList<>(List.of(
                "Recorded outbound fulfilment is a proxy for demand. Orders, invoices, returns and transfers are not counted.",
                "Before a site's first ledger observation, history is unknown. Later event-free days are recorded zero issues, assuming continuous ledger use.",
                "Depletion flags use reconciled end-of-day physical balances. They cannot measure missed sales, short-lived stockouts or unrecorded demand.",
                "Available inventory is sellable on-hand less reserved. Held or in-transit stock and incoming purchase orders are excluded.",
                "Open sales and remaining approved receiving authority are current context. They are excluded from the forecast and shortage estimate.",
                "Forecasts and replenishment quantities are advisory and do not create transactions."));
        if (!current) {
            limitations.add("Historical cutoff: today's stock is shown separately and is not used for recommendations.");
        } else if (sample.inventory().available() == null) {
            limitations.add("Availability is unknown or a selected warehouse is not operational. No replenishment recommendation was calculated.");
        }
        if (sample.warehouses().size() > 1) {
            limitations.add("Pooled results combine selected sites and can mask local shortages. They do not assume inventory transfers are possible.");
        }
        if (request.frequency() == Frequency.WEEKLY) {
            limitations.add("Complete seven-day blocks end at the selected cutoff. Partial future blocks and lead-time demand prorate the weekly prediction evenly.");
        }
        if (request.leadTimeDays() != null && request.leadTimeDays() > request.horizon()) {
            limitations.add("Lead time exceeds the forecast horizon. Reorder point and safety stock are unavailable.");
        }
        EoqAdvice eoq = eoq(request, sample, result, current);
        if (request.orderingCost() != null && eoq == null) {
            limitations.add("EOQ needs a current, evaluated, positive forecast and at least 90 consecutive fitted days. The OR engine must also accept the cost assumptions.");
        }
        return new Response("Recorded sales-fulfilment issues", sample.product(), sample.warehouses(), sample.stockAsOf(),
                sample.inventory(), sample.quality(), List.copyOf(limitations), result, eoq, sample.coverage(), sample.commitments());
    }

    static void validate(Request request, LocalDate today) {
        if (request.from().getYear() < 1900 || request.from().isAfter(request.to()) || !request.to().isBefore(today)
                || ChronoUnit.DAYS.between(request.from(), request.to()) >= 730) {
            throw new IllegalArgumentException("Choose up to 730 completed Cairo calendar days in chronological order.");
        }
        if (request.horizon() != 7 && request.horizon() != 30 && request.horizon() != 90) {
            throw new IllegalArgumentException("Forecast horizon must be 7, 30 or 90 days.");
        }
        if ((request.orderingCost() == null) != (request.holdingCost() == null)) {
            throw new IllegalArgumentException("Enter both EOQ cost assumptions or leave both blank.");
        }
        if (request.serviceLevel() != null && request.leadTimeDays() == null) {
            throw new IllegalArgumentException("Enter a lead time for the service-level assumption.");
        }
    }

    private static boolean validResult(JsonNode node) {
        return "1.0".equals(node.path("methodVersion").asText()) && node.path("history").isArray()
                && node.path("forecast").isArray() && node.path("models").isArray()
                && List.of("INSUFFICIENT_DATA", "LIMITED_BASELINE", "FORECAST").contains(node.path("status").asText());
    }

    private EoqAdvice eoq(Request request, Sample sample, JsonNode result, boolean current) {
        if (!current || request.orderingCost() == null || !"FORECAST".equals(result.path("status").asText())
                || "LIMITED".equals(result.path("confidence").asText())
                || result.path("usableBuckets").asInt() * (request.frequency() == Frequency.DAILY ? 1 : 7) < 90
                || !result.path("total").isNumber() || result.path("total").decimalValue().signum() <= 0) {
            return null;
        }
        BigDecimal annual = annualize(result.path("total").decimalValue(), BigDecimal.valueOf(request.horizon()));
        var input = new Eoq(annual, request.orderingCost(), request.holdingCost(), false, null);
        var decision = optimization.solveEoq(input, sample.product().unit(), "EGP");
        return decision.status() == Status.OPTIMAL
                ? new EoqAdvice(annual, decision.assignments().get(0).quantity(), decision.objective()) : null;
    }

    static BigDecimal annualize(BigDecimal demand, BigDecimal days) {
        return demand.multiply(BigDecimal.valueOf(365)).divide(days, 6, RoundingMode.HALF_UP);
    }
}

