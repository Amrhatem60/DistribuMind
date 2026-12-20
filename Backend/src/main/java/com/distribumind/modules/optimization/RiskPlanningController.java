package com.distribumind.modules.optimization;

import java.io.IOException;
import java.math.RoundingMode;
import java.util.ArrayList;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.distribumind.modules.planning.application.service.ForecastService;
import static com.distribumind.modules.optimization.RiskPlanningModels.*;
import static com.distribumind.modules.optimization.ProblemValidation.*;

@RestController
@RequestMapping("/api/v1/optimization/risk")
@PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
public class RiskPlanningController {
    private final RiskPlanningService service;
    private final ForecastService forecasts;
    private static final JsonMapper JSON=JsonMapper.builder().addModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule()).enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS,DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS).build();
    public RiskPlanningController(RiskPlanningService service,ForecastService forecasts){this.service=service;this.forecasts=forecasts;}
    @PostMapping("/redistribution") public RedistributionRisk redistribution(HttpServletRequest request)throws IOException{return service.redistribution(read(request,RedistributionRequest.class));}
    @PostMapping("/stress") public StressResult stress(HttpServletRequest request)throws IOException{return service.stress(read(request,Plan.class));}
    @PostMapping("/simulate") public SimulationResult simulate(HttpServletRequest request)throws IOException{return service.simulate(read(request,SimulationRequest.class));}
    @PostMapping("/robust") public OptimizationResult robust(HttpServletRequest request)throws IOException{return service.robust(read(request,Plan.class));}
    @PostMapping("/stochastic") public OptimizationResult stochastic(HttpServletRequest request)throws IOException{return service.stochastic(read(request,Plan.class));}
    @PostMapping("/erp-stress") public ErpRisk erpStress(HttpServletRequest request)throws IOException{var plan=service.authorized(read(request,ErpPlan.class));return new ErpRisk(plan,service.stress(plan));}
    @PostMapping("/erp-robust") public ErpOptimization erpRobust(HttpServletRequest request)throws IOException{var plan=service.authorized(read(request,ErpPlan.class));return new ErpOptimization(plan,service.robust(plan));}
    @PostMapping("/erp-stochastic") public ErpOptimization erpStochastic(HttpServletRequest request)throws IOException{var plan=service.authorized(read(request,ErpPlan.class));return new ErpOptimization(plan,service.stochastic(plan));}
    @PostMapping("/erp-simulate") public ErpSimulationResult erpSimulation(HttpServletRequest request)throws IOException{
        var input=read(request,ErpSimulation.class);require(input!=null&&input.simulation()!=null,"Enter simulation assumptions.");var s=input.simulation();
        var plan=service.authorized(new ErpPlan(input.productId(),input.warehouseId(),s.plan()));return new ErpSimulationResult(plan,service.simulate(new SimulationRequest(plan,s.count(),s.seed())));
    }
    @PostMapping("/forecast-stress") public ForecastRisk forecastStress(HttpServletRequest request)throws IOException{return forecast(read(request,ForecastPlan.class));}
    @PostMapping("/forecast-simulate") public ForecastSimulationResult forecastSimulation(HttpServletRequest request)throws IOException{
        var input=read(request,ForecastSimulation.class);require(input!=null,"Enter forecast simulation inputs.");var f=forecast(input.input());return new ForecastSimulationResult(f.forecast(),f.eligible(),f.plan(),f.eligible()?service.simulate(new SimulationRequest(f.plan(),input.count(),input.seed())):null);
    }
    private ForecastRisk forecast(ForecastPlan input){require(input!=null&&input.forecast()!=null&&input.plan()!=null,"Choose forecast and scenario assumptions.");
        var f=input.forecast();require(f.productId()!=null&&f.warehouseId()!=null&&f.from()!=null&&f.to()!=null&&f.frequency()!=null,"Choose current product and warehouse forecast.");
        var response=forecasts.forecast(f);var data=response.result();
        if(!"FORECAST".equals(data.path("status").asText())||!"EVALUATED".equals(data.path("confidence").asText())||!data.path("total").isNumber()||!f.to().equals(response.stockAsOf().minusDays(1)))return new ForecastRisk(response,false,null,null);
        var p=input.plan();rows(p.scenarios(),1,8,"scenarios");rows(input.demandFactors(),p.scenarios().size(),p.scenarios().size(),"demand factors");
        var rows=new ArrayList<ScenarioInput>();
        for(int i=0;i<p.scenarios().size();i++){
            var factor=input.demandFactors().get(i);nonnegative(factor,"Demand factor",false);var s=p.scenarios().get(i);
            require(s.horizonDays()!=null&&s.horizonDays()==f.horizon(),"Every scenario horizon must match forecast horizon.");
            var demand=data.path("total").decimalValue().multiply(factor).setScale(6,RoundingMode.HALF_UP);
            rows.add(new ScenarioInput(s.name(),s.probability(),demand,s.budget(),s.storage(),s.horizonDays(),s.terms(),s.recourseCapacity(),s.recoursePrice(),s.shortagePenalty(),s.maximumUnmet(),s.contributionPerServedUnit()));
        }
        var plan=service.authorized(new ErpPlan(f.productId(),f.warehouseId(),new Plan(p.unit(),p.integer(),p.openingAvailable(),p.suppliers(),rows,p.fixedOrders())));
        return new ForecastRisk(response,true,plan,service.stress(plan));
    }
    private static <T> T read(HttpServletRequest request,Class<T> type)throws IOException{
        byte[] bytes=request.getInputStream().readNBytes(256*1024+1);if(bytes.length>256*1024)throw new IllegalArgumentException("Scenario exceeds 256 KiB.");
        try{return JSON.readValue(bytes,type);}catch(com.fasterxml.jackson.core.JsonProcessingException invalid){throw new IllegalArgumentException("Invalid scenario fields or numeric values.");}
    }
}
