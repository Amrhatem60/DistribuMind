package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static com.distribumind.modules.optimization.RiskPlanningModels.*;
import static com.distribumind.modules.optimization.OptimizationModel.Status;

class RiskPlanningTest {
    private final RiskPlanningService service=new RiskPlanningService(new OptimizationService(),mock(AdvancedProcurementService.class));
    static BigDecimal n(long value){return BigDecimal.valueOf(value);}static BigDecimal d(String value){return new BigDecimal(value);}
    static void eq(String expected,BigDecimal actual){assertNotNull(actual);assertEquals(0,d(expected).compareTo(actual));}
    static ScenarioInput scenario(String name,String probability,int demand,Map<String,Terms> terms){return new ScenarioInput(name,d(probability),n(demand),n(1000),n(500),30,terms,n(100),n(3),n(10),n(0),n(5));}
    static Plan reference(boolean buying){var terms=buying?Map.of("A",new Terms(n(1),n(0),n(500),5)):Map.<String,Terms>of();return new Plan("EA",true,buying?n(0):n(100),buying?List.of(new Supplier("A",true,n(0),n(1),n(0))):List.of(),List.of(scenario("Low","0.20",80,terms),scenario("Base","0.50",100,terms),scenario("High","0.30",140,terms)),buying?null:Map.of());}
    @Test void exactReferenceAndReproducibleSampling(){
        var plan=reference(false);var stress=service.stress(plan);eq("108",stress.exact().expectedDemand());eq("0.30",stress.exact().shortageProbability());eq("12",stress.exact().expectedUnmet());eq("40",stress.worstUnmet());
        var request=new SimulationRequest(plan,10000,42L);var draws=service.simulate(request);assertEquals(draws,service.simulate(request));
        assertTrue(draws.demand().mean().subtract(n(108)).abs().compareTo(n(2))<0);eq("100",draws.demand().median());eq("80",draws.demand().p05());eq("140",draws.demand().p95());assertEquals(10000,draws.demand().histogram().stream().mapToInt(Histogram::count).sum());
    }
    @Test void robustCoversEveryScenario(){var plan=reference(true);var result=service.robust(plan);assertEquals(Status.OPTIMAL,result.solver().status());eq("140",result.orders().get("A"));eq("140",result.solver().objective());assertTrue(result.assessment().outcomes().stream().allMatch(Outcome::demandCovered));eq("80",result.baselineOrders().get("A"));eq("60",result.baseProtectionCost());}
    @Test void recourseIsNonanticipative(){var result=service.stochastic(reference(true));assertEquals(Status.OPTIMAL,result.solver().status());eq("100",result.orders().get("A"));eq("40",result.assessment().outcomes().get(2).recourse());eq("0",result.assessment().outcomes().get(0).recourse());eq("136",result.solver().objective());eq("0",result.assessment().exact().expectedUnmet());}
    @Test void invalidProbabilitiesAndInfeasibleStress(){var p=reference(true);var rows=new ArrayList<>(p.scenarios());rows.set(2,scenario("High","0.20",140,rows.get(2).terms()));assertThrows(IllegalArgumentException.class,()->service.stochastic(new Plan(p.unit(),p.integer(),p.openingAvailable(),p.suppliers(),rows,null)));var unavailable=Map.of("A",new Terms(n(1),n(0),n(500),31));rows.set(2,scenario("High","0.30",140,unavailable));var robust=service.robust(new Plan(p.unit(),p.integer(),p.openingAvailable(),p.suppliers(),rows,null));assertEquals(Status.INFEASIBLE,robust.solver().status());}
    @Test void fixedPlanExposureAndBudget(){var plan=reference(true);var terms=Map.of("A",new Terms(n(2),n(1),n(90),31));var bad=new ScenarioInput("Adverse",ONE,n(140),n(200),n(80),30,terms,n(0),n(0),n(0),n(0),n(5));var result=service.stress(new Plan("EA",true,n(10),plan.suppliers(),List.of(bad),Map.of("A",n(100))));var outcome=result.outcomes().get(0);assertTrue(outcome.lateOrder());assertTrue(outcome.exceedsBudget());assertTrue(outcome.exceedsSupply());assertTrue(outcome.exceedsStorage());eq("130",outcome.unmet());eq("300",outcome.cost());}
    @Test void fixedRedistributionRespectsBaselineAndExposesAdverseShortage(){
        var risk=new RiskPlanningService(new OptimizationService(),new AdvancedProcurementService(new OptimizationService(),mock(org.springframework.jdbc.core.JdbcTemplate.class)));
        var base=new AdvancedProcurementModels.RebalanceRequest("EA",true,List.of(new AdvancedProcurementModels.Site("A",n(100),n(20),n(0),n(30)),new AdvancedProcurementModels.Site("B",n(5),n(80),n(10),n(5))),List.of(new AdvancedProcurementModels.Lane("A","B",n(2),n(40))));
        var request=new RedistributionRequest(base,null,List.of(new RedistributionScenario("Base",Map.of("A",n(20),"B",n(80)),ONE,ONE),new RedistributionScenario("Adverse",Map.of("A",n(40),"B",n(100)),d("0.5"),d("1.25"))));
        var result=risk.redistribution(request);eq("40",result.transfers().get(0).quantity());eq("30",result.outcomes().get(0).projectedShortage());assertTrue(result.outcomes().get(1).sourceBufferViolated());assertTrue(result.outcomes().get(1).routeCapacityViolated());eq("100",result.outcomes().get(1).transferCost());
    }
    @Test void robustSupplierSwitchUnderPrices(){
        var suppliers=List.of(new Supplier("A",true,n(0),n(1),n(0)),new Supplier("B",true,n(0),n(1),n(0)));
        var base=Map.of("A",new Terms(n(1),n(0),n(100),5),"B",new Terms(n(2),n(0),n(100),5));
        var adverse=Map.of("A",new Terms(n(4),n(0),n(100),5),"B",new Terms(n(2),n(0),n(100),5));
        var p=new Plan("EA",true,n(0),suppliers,List.of(scenario("Base","0.5",100,base),scenario("Price shock","0.5",100,adverse)),null);
        var result=service.robust(p);eq("100",result.orders().get("B"));eq("0",result.orders().get("A"));eq("200",result.solver().objective());eq("100",result.baselineOrders().get("A"));eq("100",result.baseProtectionCost());
    }
    @Test void budgetAndCapacityProbability(){
        var supplier=new Supplier("A",true,n(0),n(1),n(0));var normal=Map.of("A",new Terms(n(1),n(0),n(100),5));var shock=Map.of("A",new Terms(n(2),n(0),n(90),31));
        var low=new ScenarioInput("Base",d("0.7"),n(100),n(110),n(100),30,normal,null,null,null,null,n(5));
        var high=new ScenarioInput("Shock",d("0.3"),n(100),n(110),n(80),30,shock,null,null,null,null,n(5));
        var plan=new Plan("EA",true,n(0),List.of(supplier),List.of(low,high),Map.of("A",n(100)));var exact=service.stress(plan).exact();eq("0.3",exact.budgetProbability());eq("0.3",exact.capacityProbability());eq("130",exact.expectedCost());eq("30",exact.expectedUnmet());
        var simulated=service.simulate(new SimulationRequest(plan,10000,42L));assertEquals(simulated.budgetProbability(),simulated.capacityProbability());assertTrue(simulated.budgetProbability().subtract(d("0.3")).abs().compareTo(d("0.02"))<0);
    }
    private static final BigDecimal ONE=BigDecimal.ONE;
}
