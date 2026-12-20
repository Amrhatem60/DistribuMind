package com.distribumind.modules.optimization;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.core.StreamReadFeature;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static com.distribumind.modules.optimization.AdvancedProcurementModels.*;

@RestController
@RequestMapping("/api/v1/optimization/procurement")
public class AdvancedProcurementController {
    private static final JsonMapper JSON=JsonMapper.builder().addModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
            DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS).build();
    private final AdvancedProcurementService service;
    private final ProcurementForecast forecast;
    public AdvancedProcurementController(AdvancedProcurementService service,ProcurementForecast forecast){this.service=service;this.forecast=forecast;}

    @PostMapping("/eoq") @PreAuthorize("hasAnyRole('MANAGER','PURCHASING','SUPER_ADMIN')")
    public EoqResult eoq(HttpServletRequest request)throws IOException{return service.eoq(read(request,EoqRequest.class));}
    @PostMapping("/forecast-eoq") @PreAuthorize("hasAnyRole('MANAGER','PURCHASING','SUPER_ADMIN')")
    public ForecastEoqResult forecastEoq(HttpServletRequest request)throws IOException{return forecast.evaluate(read(request,ForecastEoqRequest.class));}
    @PostMapping("/forecast-periods") @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public ForecastPeriodsResult forecastPeriods(HttpServletRequest request)throws IOException{return forecast.periods(read(request,ForecastPeriodsRequest.class));}
    @PostMapping("/supplier") @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public PurchaseResult supplier(HttpServletRequest request)throws IOException{return service.purchase(read(request,PurchaseRequest.class));}
    @PostMapping("/periods") @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public PeriodResult periods(HttpServletRequest request)throws IOException{return service.periods(read(request,PeriodRequest.class));}
    @PostMapping("/rebalance") @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public RebalanceResult rebalance(HttpServletRequest request)throws IOException{return service.rebalance(read(request,RebalanceRequest.class));}
    @PostMapping("/rebalance-erp") @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public RebalanceResult rebalanceErp(HttpServletRequest request)throws IOException{return service.rebalanceErp(read(request,ErpRebalanceRequest.class));}
    @GetMapping("/context/{productId}") @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public Context context(@PathVariable UUID productId){return service.context(productId);}

    private static <T> T read(HttpServletRequest request,Class<T> type)throws IOException{
        byte[] bytes=request.getInputStream().readNBytes(256*1024+1);
        if(bytes.length>256*1024)throw new IllegalArgumentException("The scenario exceeds 256 KiB.");
        try{return JSON.readValue(bytes,type);}
        catch(com.fasterxml.jackson.core.JsonProcessingException invalid){throw new IllegalArgumentException("Invalid scenario fields or numeric values.");}
    }
}
