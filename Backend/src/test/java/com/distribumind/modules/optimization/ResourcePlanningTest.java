package com.distribumind.modules.optimization;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static com.distribumind.modules.optimization.ResourcePlanningModels.*;
import static com.distribumind.modules.optimization.OptimizationModel.Status;

class ResourcePlanningTest {
    private final ResourcePlanningService service=new ResourcePlanningService(new OptimizationService(),mock(AdvancedProcurementService.class));
    static BigDecimal n(long n){return BigDecimal.valueOf(n);}
    static void eq(long expected,BigDecimal value){assertNotNull(value);assertEquals(0,n(expected).compareTo(value));}
    static LoadItem item(String name,int weight,int volume,int value){return new LoadItem(name,"order",true,true,n(1),n(weight),n(volume),n(value));}
    @Test void knapsackReferenceAndVolume(){
        var items=List.of(item("A",6,3,30),item("B",5,4,24),item("C",5,4,25),item("D",4,1,18));
        var result=service.load(new LoadPlan(n(10),n(10),items));assertEquals(Status.OPTIMAL,result.solver().status());eq(49,result.totalContribution());eq(1,result.decisions().get(1).quantity());eq(1,result.decisions().get(2).quantity());
        eq(48,service.load(new LoadPlan(n(10),n(4),items)).totalContribution());
    }
    @Test void assignmentReference(){
        var teams=List.of(new Team("A",n(1),1),new Team("B",n(1),1),new Team("C",n(1),1));
        var tasks=List.of(new Task("1",n(1),true,n(1)),new Task("2",n(1),true,n(1)),new Task("3",n(1),true,n(1)));
        var matches=new ArrayList<Match>();int[][] costs={{9,2,7},{6,4,3},{5,8,1}};
        for(int i=0;i<3;i++)for(int j=0;j<3;j++)matches.add(new Match(teams.get(i).name(),tasks.get(j).name(),true,n(costs[i][j])));
        var result=service.assignment(new AssignmentPlan(teams,tasks,matches,false));eq(9,result.totalCost());
        matches.removeIf(m->m.task().equals("1"));assertEquals(Status.INFEASIBLE,service.assignment(new AssignmentPlan(teams,tasks,matches,false)).solver().status());
    }
    @Test void sharedCapacityAndEpsilon(){
        var resources=List.of(new Resource("Labor","hours",n(5)));
        var a=new Activity("A","EA",Domain.LOTS,true,n(0),n(5),n(1),n(2),n(0),n(3),n(1),Map.of("Labor",n(1)),null);
        var b=new Activity("B","EA",Domain.CONTINUOUS,true,n(0),n(5),n(1),n(1),n(0),n(1),n(1),Map.of("Labor",n(1)),null);
        var plan=new CapacityPlan(resources,List.of(a,b),Objective.CONTRIBUTION,n(8),null,null);
        eq(12,service.capacity(plan).totalContribution());
        var alternatives=service.strategies(new Strategies(plan,List.of(n(2),n(4),n(6))));eq(2,alternatives.get(0).totalCost());eq(4,alternatives.get(1).totalCost());assertEquals(Status.INFEASIBLE,alternatives.get(2).solver().status());
    }
    @Test void fixedActivationMultiplesAndExclusiveResource(){
        var resources=List.of(new Resource("Hours","h",n(10)));
        var a=new Activity("A","EA",Domain.LOTS,true,n(2),n(10),n(2),n(1),n(3),n(2),n(1),Map.of("Hours",n(1)),"exclusive");
        var b=new Activity("B","EA",Domain.LOTS,true,n(2),n(10),n(2),n(1),n(0),n(1),n(1),Map.of("Hours",n(1)),"exclusive");
        var result=service.capacity(new CapacityPlan(resources,List.of(a,b),Objective.CONTRIBUTION,n(9),null,null));
        eq(9,result.totalContribution());eq(6,result.decisions().get(0).quantity());eq(0,result.decisions().get(1).quantity());eq(9,result.totalCost());
    }
    @Test void workloadBalancingAndOptionalTask(){
        var teams=List.of(new Team("A",n(3),3),new Team("B",n(3),3));var tasks=List.of(new Task("X",n(2),true,n(1)),new Task("Y",n(1),false,n(1)));
        var matches=List.of(new Match("A","X",true,n(1)),new Match("A","Y",true,n(1)),new Match("B","X",true,n(4)),new Match("B","Y",true,n(4)));
        var result=service.assignment(new AssignmentPlan(teams,tasks,matches,true));eq(5,result.totalCost());eq(2,result.totalCoverage());
    }
    @Test void comparisonBoundAndMissingInputs(){
        var p=new CapacityPlan(List.of(new Resource("Labor","h",n(2))),List.of(new Activity("A","EA",Domain.LOTS,true,n(0),n(2),n(1),n(1),n(0),n(2),n(1),Map.of("Labor",n(1)),null)),Objective.COVERAGE,n(2),null,null);
        assertEquals(2,service.compare(new ScenarioComparison(List.of(p,p),null)).size());
        assertThrows(IllegalArgumentException.class,()->service.compare(new ScenarioComparison(List.of(p,p,p,p),null)));
        assertThrows(IllegalArgumentException.class,()->service.load(new LoadPlan(n(10),null,List.of(item("A",1,1,1)))));
    }
    @Test void productTransportConservation(){
        var products=List.of(new Product("Water","EA",true,n(1),n(1)),new Product("Rice","KG",true,n(2),n(1)));
        var stocks=List.of(new Stock("A","Water",n(3)),new Stock("A","Rice",n(2)),new Stock("B","Water",n(3)));
        var demands=List.of(new Requirement("C","Water",n(4)),new Requirement("C","Rice",n(2)));
        var routes=List.of(new Route("AC","A","C",n(6),n(10),n(0)),new Route("BC","B","C",n(3),n(10),n(0)));
        var offers=List.of(new ShippingOffer("AC","Water",n(1),true),new ShippingOffer("AC","Rice",n(2),true),new ShippingOffer("BC","Water",n(3),true));
        var r=service.transport(new TransportPlan(products,stocks,demands,routes,offers,null));assertEquals(Status.OPTIMAL,r.solver().status());eq(12,r.totalCost());eq(2,r.decisions().get(0).quantity());eq(2,r.decisions().get(1).quantity());eq(2,r.decisions().get(2).quantity());
    }
}
