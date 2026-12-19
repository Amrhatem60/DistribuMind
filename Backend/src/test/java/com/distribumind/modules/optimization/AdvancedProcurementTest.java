package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static com.distribumind.modules.optimization.AdvancedProcurementModels.*;
import static com.distribumind.modules.optimization.OptimizationModel.*;

class AdvancedProcurementTest {
    final AdvancedProcurementService service=new AdvancedProcurementService(new OptimizationService(),mock(JdbcTemplate.class));
    static BigDecimal n(long value){return BigDecimal.valueOf(value);}
    static void eq(long expected,BigDecimal actual){assertNotNull(actual);assertEquals(0,n(expected).compareTo(actual));}

    @Test void eoqReferenceAndConstrainedMultiples(){
        var tiers=List.of(new Tier(n(0),n(5)));
        var reference=service.eoq(new EoqRequest(n(10000),n(100),n(2),n(0),n(1),null,null,null,null,null,n(500),Discount.ALL_UNITS,tiers));
        eq(1000,reference.recommended().quantity());eq(1000,reference.recommended().orderingAnnual());
        eq(1000,reference.recommended().holdingAnnual());eq(52000,reference.recommended().totalAnnual());
        var constrained=service.eoq(new EoqRequest(n(10000),n(100),n(2),n(300),n(100),n(1000),n(650),n(3200),n(50),10,null,Discount.ALL_UNITS,tiers));
        eq(600,constrained.recommended().quantity());eq(3100,constrained.utilization().get("Order budget used"));
        var impossible=service.eoq(new EoqRequest(n(10000),n(100),n(2),n(700),n(100),n(600),null,null,null,null,null,Discount.ALL_UNITS,tiers));
        assertEquals(Status.INFEASIBLE,impossible.status());
    }
    @Test void priceBreaksAndIncrementalPricing(){
        var tiers=List.of(new Tier(n(0),n(10)),new Tier(n(1200),n(8)));
        var all=service.eoq(new EoqRequest(n(10000),n(100),n(2),n(0),n(100),n(1200),null,null,null,null,null,Discount.ALL_UNITS,tiers));
        eq(1200,all.recommended().quantity());eq(9600,all.recommended().purchasePerOrder());
        var incremental=service.eoq(new EoqRequest(n(10000),n(100),n(2),n(1300),n(100),n(1300),null,null,null,null,null,Discount.INCREMENTAL,tiers));
        eq(12800,incremental.recommended().purchasePerOrder());
        var optimalIncremental=service.eoq(new EoqRequest(n(10000),n(100),n(2),n(0),n(100),n(6000),null,null,null,null,null,Discount.INCREMENTAL,tiers));
        eq(5000,optimalIncremental.recommended().quantity());eq(90000,optimalIncremental.recommended().totalAnnual());
    }
    @Test void supplierReferenceAndBudget(){
        var products=List.of(new Product("Water","EA",n(500),n(0),n(1)));
        var offers=List.of(offer("A",8,200),offer("B",10,400),offer("C",12,500));
        var result=service.purchase(new PurchaseRequest(products,offers,n(5000),n(500),7,List.of(n(0),n(0),n(500))));
        assertEquals(Status.OPTIMAL,result.solver().status());eq(4600,result.solver().objective());
        eq(200,result.orders().get(0).quantity());eq(300,result.orders().get(1).quantity());
        assertNull(result.solver().comparison()); // 6,000 baseline exceeds the 5,000 budget
        assertEquals(Status.INFEASIBLE,service.purchase(new PurchaseRequest(products,offers,n(4599),null,7,null)).solver().status());
    }
    @Test void multiPeriodConservationLeadTimeAndCosts(){
        var rows=List.of(new Period("Week 1",n(10),n(5),n(0),n(20)),new Period("Week 2",n(15),n(5),n(5),n(20)),
                new Period("Week 3",n(10),n(0),n(0),n(20)));
        var result=service.periods(new PeriodRequest("EA",n(10),rows,1,n(2),n(1),n(3),n(0),n(1),n(20),n(0),n(100),true,null));
        assertEquals(Status.OPTIMAL,result.solver().status());eq(0,result.schedule().get(0).endingInventory());
        eq(10,result.schedule().get(0).order());eq(10,result.schedule().get(1).plannedArrival());
        eq(0,result.schedule().get(2).endingInventory());eq(40,result.purchase());eq(6,result.ordering());eq(0,result.holding());
        assertEquals(Status.INFEASIBLE, service.periods(new PeriodRequest("EA",n(0),rows,1,n(2),n(1),n(3),n(0),n(1),n(20),n(0),n(100),true,null)).solver().status());
    }
    @Test void rebalanceProtectsBufferAndLeavesShortage(){
        var sites=List.of(new Site("A",n(100),n(20),n(0),n(30)),new Site("B",n(5),n(80),n(10),n(5)));
        var result=service.rebalance(new RebalanceRequest("EA",true,sites,List.of(new Lane("A","B",n(2),n(40)))));
        assertEquals(Status.OPTIMAL,result.solver().status());eq(40,result.coveredShortage());eq(80,result.solver().objective());
        eq(40,result.balances().get(0).projectedAvailable());eq(30,result.remainingShortage());
    }
    @Test void inventoryHoldingAndDiversificationAreExplicit(){
        var result=service.periods(new PeriodRequest("EA",n(10),List.of(new Period("P1",n(0),n(0),n(0),n(0)),
                new Period("P2",n(10),n(0),n(0),n(0))),1,n(5),n(2),n(10),n(0),n(1),n(10),n(0),n(0),true,null));
        eq(20,result.holding());eq(20,result.solver().objective());
        var purchase=service.purchase(new PurchaseRequest(List.of(new Product("Water","EA",n(100),n(0),null)),
                List.of(offer("A",8,100),offer("B",10,100)),null,null,null,null,2));
        eq(802,purchase.solver().objective());assertEquals(2,purchase.orders().size());
    }
    @Test void futureAuthorityDoesNotReleaseCurrentCommitments(){
        var result=service.rebalance(new RebalanceRequest("EA",true,List.of(new Site("A",n(100),n(60),n(100),n(30)),
                new Site("B",n(0),n(100),n(0),n(0))),List.of(new Lane("A","B",n(1),n(100)))));
        eq(10,result.coveredShortage());eq(100,result.baselineShortage());
    }
    private Offer offer(String name,int price,int capacity){return new Offer(name,"Water",true,n(price),n(0),n(0),n(capacity),n(0),n(1),3,"Assumed","Explicit reference");}
}
