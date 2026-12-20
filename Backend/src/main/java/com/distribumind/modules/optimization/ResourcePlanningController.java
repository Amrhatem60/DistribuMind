package com.distribumind.modules.optimization;

import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.core.StreamReadFeature;
import static com.distribumind.modules.optimization.ResourcePlanningModels.*;

@RestController
@RequestMapping("/api/v1/optimization/resources")
@PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
public class ResourcePlanningController {
    private final ResourcePlanningService service;
    private static final JsonMapper JSON=JsonMapper.builder().addModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule()).enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS,DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS).build();
    private final com.distribumind.modules.planning.application.service.ForecastService forecasts;
    private final com.distribumind.modules.delivery.application.service.VehicleService vehicles;
    private final com.distribumind.modules.catalog.application.service.CatalogService catalog;
    public ResourcePlanningController(ResourcePlanningService service,com.distribumind.modules.planning.application.service.ForecastService forecasts,
                                      com.distribumind.modules.delivery.application.service.VehicleService vehicles,com.distribumind.modules.catalog.application.service.CatalogService catalog){this.service=service;this.forecasts=forecasts;this.vehicles=vehicles;this.catalog=catalog;}
    @PostMapping("/capacity") public PlanResult capacity(HttpServletRequest request)throws IOException{return service.capacity(read(request,CapacityPlan.class));}
    @PostMapping("/load") public PlanResult load(HttpServletRequest request)throws IOException{return service.load(read(request,LoadPlan.class));}
    @PostMapping("/assignment") public PlanResult assignment(HttpServletRequest request)throws IOException{return service.assignment(read(request,AssignmentPlan.class));}
    @PostMapping("/transport") public PlanResult transport(HttpServletRequest request)throws IOException{return service.transport(read(request,TransportPlan.class));}
    @PostMapping("/compare") public java.util.List<PlanResult> compare(HttpServletRequest request)throws IOException{return service.compare(read(request,ScenarioComparison.class));}
    @PostMapping("/strategies") public java.util.List<PlanResult> strategies(HttpServletRequest request)throws IOException{return service.strategies(read(request,Strategies.class));}
    @PostMapping("/erp-capacity") public PlanResult erpCapacity(HttpServletRequest request)throws IOException{return service.erpCapacity(read(request,ErpCapacity.class));}
    @PostMapping("/erp-transport") public PlanResult erpTransport(HttpServletRequest request)throws IOException{return service.erpTransport(read(request,ErpTransport.class));}
    @PostMapping("/forecast-capacity") public ForecastPlanResult forecastCapacity(HttpServletRequest request)throws IOException{
        var input=read(request,ForecastCapacity.class);if(input.forecast()==null||input.plan()==null||input.plan().activities()==null||input.plan().activities().size()!=1)throw new IllegalArgumentException("Choose a single product forecast and planning activity.");
        var f=input.forecast();if(f.productId()==null||f.warehouseId()==null||f.from()==null||f.to()==null||f.frequency()==null)throw new IllegalArgumentException("Choose a product and warehouse.");
        var response=forecasts.forecast(f);var data=response.result();
        if(!"FORECAST".equals(data.path("status").asText())||!"EVALUATED".equals(data.path("confidence").asText())||!data.path("total").isNumber()||!f.to().equals(response.stockAsOf().minusDays(1)))return new ForecastPlanResult(response,null);
        var a=input.plan().activities().get(0);if(a==null||a.maximum()==null||!java.util.Objects.equals(a.name(),input.activity())||!java.util.Objects.equals(a.unit(),response.product().unit()))throw new IllegalArgumentException("Forecast activity unit mismatch.");
        var upper=data.path("total").decimalValue().setScale(6,java.math.RoundingMode.FLOOR).min(a.maximum());
        var constrained=new Activity(a.name(),a.unit(),a.domain(),a.eligible(),a.minimum(),upper,a.multiple(),a.cost(),a.fixedCost(),a.contribution(),a.coverage(),a.use(),a.exclusiveGroup());
        var p=input.plan();return new ForecastPlanResult(response,service.erpCapacity(new ErpCapacity(f.productId(),f.warehouseId(),new CapacityPlan(p.resources(),java.util.List.of(constrained),p.objective(),p.budget(),p.minimumCoverage(),p.baseline()),a.name())));
    }
    @PostMapping("/erp-load") public PlanResult erpLoad(HttpServletRequest request)throws IOException{
        var input=read(request,VehicleLoad.class);
        if(input.vehicleId()==null||input.assumptions()==null||input.measuredItems()==null||input.assumptions().size()+input.measuredItems().size()>24)throw new IllegalArgumentException("Choose one vehicle and up to 24 load items.");
        var vehicle=vehicles.list().stream().filter(v->v.id().equals(input.vehicleId())&&v.active()).findFirst().orElseThrow(()->new IllegalArgumentException("Active vehicle unavailable."));
        if(!"kg".equalsIgnoreCase(vehicle.capacityUnit())||vehicle.capacity()==null||vehicle.volumeCapacityM3()==null||vehicle.capacity().signum()<=0||vehicle.volumeCapacityM3().signum()<=0)throw new IllegalArgumentException("Verified kg and m3 vehicle capacity is unavailable.");
        var items=new java.util.ArrayList<>(input.assumptions());
        for(var item:input.measuredItems()){
            if(item==null||item.productId()==null)throw new IllegalArgumentException("Choose a measured product.");
            var p=catalog.getProduct(item.productId());
            if(!p.dispatchDimensionsVerified()||p.weight()==null||p.volume()==null||p.weight().signum()<=0||p.volume().signum()<=0)throw new IllegalArgumentException("Verified product dimensions are unavailable.");
            items.add(new LoadItem(item.name(),p.unitName(),item.indivisible(),item.eligible(),item.quantity(),p.weight(),p.volume(),item.benefit()));
        }
        return service.load(new LoadPlan(vehicle.capacity(),vehicle.volumeCapacityM3(),items));
    }
    private static <T> T read(HttpServletRequest request,Class<T> type)throws IOException{
        byte[] bytes=request.getInputStream().readNBytes(256*1024+1);
        if(bytes.length>256*1024)throw new IllegalArgumentException("Scenario exceeds 256 KiB.");
        try{return JSON.readValue(bytes,type);}catch(com.fasterxml.jackson.core.JsonProcessingException invalid){throw new IllegalArgumentException("Invalid scenario fields or numeric values.");}
    }
}
