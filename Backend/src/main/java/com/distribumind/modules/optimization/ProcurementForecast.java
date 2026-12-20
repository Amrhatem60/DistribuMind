package com.distribumind.modules.optimization;

import com.distribumind.modules.planning.application.service.ForecastService;
import com.distribumind.modules.planning.presentation.dto.ForecastDtos;
import java.time.Instant;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import static com.distribumind.modules.optimization.AdvancedProcurementModels.*;
import static com.distribumind.modules.optimization.ProblemValidation.*;

@Service
public class ProcurementForecast {
    private final ForecastService forecasts;
    private final AdvancedProcurementService procurement;
    private final JdbcTemplate jdbc;
    public ProcurementForecast(ForecastService forecasts,AdvancedProcurementService procurement,JdbcTemplate jdbc){
        this.forecasts=forecasts;this.procurement=procurement;this.jdbc=jdbc;
    }
    private void validateMultiple(java.util.UUID product,java.math.BigDecimal multiple){
        positive(multiple,"Order multiple",false);
        Boolean decimal=jdbc.queryForObject("SELECT u.allows_decimal FROM products p JOIN units u ON u.id=p.unit_id WHERE p.id=?",Boolean.class,product);
        int precision=Boolean.TRUE.equals(decimal)?3:0;
        require(multiple.stripTrailingZeros().scale()<=precision,"Purchase multiple must respect the authorized product unit precision.");
    }

    @PreAuthorize("hasAnyRole('MANAGER','PURCHASING','SUPER_ADMIN')")
    public ForecastEoqResult evaluate(ForecastEoqRequest request){
        require(request!=null&&request.forecast()!=null&&request.constraints()!=null,"Choose forecast inputs and order assumptions.");
        var f=request.forecast();var c=request.constraints();
        require(f.productId()!=null&&f.warehouseId()!=null&&f.from()!=null&&f.to()!=null&&f.frequency()!=null,"Choose one product, warehouse and history.");
        require(f.leadTimeDays()==null||f.leadTimeDays()>=1&&f.leadTimeDays()<=90,"Lead time must be within 1–90 days.");
        require(f.serviceLevel()==null||f.serviceLevel().compareTo(java.math.BigDecimal.valueOf(50))>=0&&
                f.serviceLevel().compareTo(java.math.BigDecimal.valueOf(99))<=0,"Service level must be 50–99 percent.");
        positive(c.orderingCost(),"Ordering cost",false);positive(c.holdingCost(),"Holding cost",false);
        var response=forecasts.forecast(new ForecastDtos.Request(f.productId(),f.warehouseId(),f.from(),f.to(),f.frequency(),
                f.horizon(),f.leadTimeDays(),f.serviceLevel(),c.orderingCost(),c.holdingCost()));
        if(response.eoq()==null)return new ForecastEoqResult(response,Instant.now(),null);
        validateMultiple(f.productId(),c.multiple());
        var safety=response.result().path("inventoryPlan").path("safetyStock");
        var buffer=safety.isNumber()?safety.decimalValue().setScale(6,java.math.RoundingMode.CEILING):c.safetyStock();
        var input=new EoqRequest(response.eoq().annualizedDemand(),c.orderingCost(),c.holdingCost(),c.minimum(),c.multiple(),c.maximum(),
                c.storageCapacity(),c.orderBudget(),buffer,f.leadTimeDays(),c.baseline(),c.discount(),c.tiers());
        return new ForecastEoqResult(response,Instant.now(),procurement.eoq(input));
    }

    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public ForecastPeriodsResult periods(ForecastPeriodsRequest request){
        require(request!=null&&request.forecast()!=null&&request.constraints()!=null,"Choose forecast and period assumptions.");
        var f=request.forecast();var c=request.constraints();int days=request.periodDays();
        require(days==7||days==30,"Choose seven-day or thirty-day planning periods.");
        require(f.productId()!=null&&f.warehouseId()!=null&&f.from()!=null&&f.to()!=null&&f.frequency()==ForecastDtos.Frequency.DAILY,
                "Choose a daily single-site forecast with a completed history.");
        var response=forecasts.forecast(new ForecastDtos.Request(f.productId(),f.warehouseId(),f.from(),f.to(),f.frequency(),f.horizon(),null,null,null,null));
        var data=response.result();
        if(!"FORECAST".equals(data.path("status").asText())||"LIMITED".equals(data.path("confidence").asText())||response.inventory().available()==null||
                !f.to().equals(response.stockAsOf().minusDays(1)))return new ForecastPeriodsResult(response,Instant.now(),null);
        validateMultiple(f.productId(),c.multiple());
        var points=data.path("forecast");
        require(points.isArray()&&points.size()==f.horizon(),"Forecast must contain all daily points.");
        int count=(points.size()+days-1)/days;
        require(c.periods()!=null&&c.periods().size()==count,"Enter receiving and capacity assumptions for every forecast period.");
        var periods=new java.util.ArrayList<Period>();
        var confirmedTotal=java.math.BigDecimal.ZERO;var incomingTotal=java.math.BigDecimal.ZERO;
        for(int i=0;i<count;i++){
            var assumptions=c.periods().get(i);var demand=java.math.BigDecimal.ZERO;
            int end=Math.min((i+1)*days,points.size());
            for(int j=i*days;j<end;j++){
                var quantity=points.get(j).path("quantity");
                require(quantity.isNumber(),"A forecast quantity is unavailable.");
                demand=demand.add(quantity.decimalValue());
            }
            nonnegative(assumptions.confirmedUnreserved(),"Confirmed unreserved commitments",false);
            nonnegative(assumptions.authorizedIncoming(),"Authorized incoming",false);
            confirmedTotal=confirmedTotal.add(assumptions.confirmedUnreserved());incomingTotal=incomingTotal.add(assumptions.authorizedIncoming());
            periods.add(new Period(points.get(i*days).path("date").asText()+" to "+points.get(end-1).path("through").asText(),
                    demand.setScale(6,java.math.RoundingMode.HALF_UP),assumptions.confirmedUnreserved(),assumptions.authorizedIncoming(),assumptions.purchaseCapacity()));
        }
        require(confirmedTotal.compareTo(response.commitments().unreservedDemand())==0,
                "Allocate all known confirmed unreserved demand ("+response.commitments().unreservedDemand().toPlainString()+") across planning periods; actual due dates are not inferred.");
        require(incomingTotal.compareTo(response.commitments().authorizedIncoming())<=0,
                "Entered scheduled receipts exceed the recorded authorized total.");
        var input=new PeriodRequest(response.product().unit(),response.inventory().available(),periods,c.leadPeriods(),c.unitCost(),c.holdingPerPeriod(),
                c.orderingCost(),c.minimum(),c.multiple(),c.storageCapacity(),c.endingBuffer(),c.budget(),c.demandIncludesCommitments(),c.baseline());
        return new ForecastPeriodsResult(response,Instant.now(),procurement.periods(input));
    }
}
