package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static com.distribumind.modules.optimization.AdvancedProcurementModels.*;
import static com.distribumind.modules.optimization.OptimizationModel.*;
import static com.distribumind.modules.optimization.ProblemValidation.*;
import static com.distribumind.modules.optimization.SolutionVerifier.CALCULATION;

final class ConstrainedEoq {
    private static final BigDecimal ZERO=BigDecimal.ZERO, TWO=BigDecimal.valueOf(2);

    private ConstrainedEoq() {}

    static EoqResult calculate(EoqRequest r) {
        require(r!=null,"Enter order assumptions.");
        positive(r.annualDemand(),"Annual demand",false);
        positive(r.orderingCost(),"Ordering cost",false);
        positive(r.holdingCost(),"Annual holding cost",false);
        positive(r.multiple(),"Order multiple",false);
        nonnegative(r.minimum(),"Minimum quantity",false);
        for(var value:List.of(r.maximum()==null?ZERO:r.maximum(),r.storageCapacity()==null?ZERO:r.storageCapacity(),
                r.orderBudget()==null?ZERO:r.orderBudget(),r.safetyStock()==null?ZERO:r.safetyStock())) nonnegative(value,"Quantity or cost limit",false);
        require(r.leadDays()==null||r.leadDays()>=0&&r.leadDays()<=365,"Lead time must be 0–365 days.");
        require(r.discount()!=null,"Choose a discount rule.");
        rows(r.tiers(),1,12,"price tiers");
        BigDecimal prev=null, price=null;
        for(var tier:r.tiers()) {
            nonnegative(tier.from(),"Tier threshold",false);nonnegative(tier.unitCost(),"Unit purchasing cost",false);
            require(prev==null?tier.from().signum()==0:tier.from().compareTo(prev)>0&&tier.unitCost().compareTo(price)<=0,
                    "Start at zero; thresholds must increase and prices must not increase.");
            prev=tier.from();price=tier.unitCost();
        }
        var reference=EoqModel.solve(new Eoq(r.annualDemand(),r.orderingCost(),r.holdingCost(),false,null));
        require(reference.status()==Status.OPTIMAL,"The base EOQ could not be independently verified.");
        var root=reference.assignments().get(0).quantity();
        BigDecimal minIndex=ceil(r.minimum(),r.multiple()).max(BigDecimal.ONE);
        BigDecimal top=r.maximum()==null?new BigDecimal("1000000000"):r.maximum();
        if(r.storageCapacity()!=null) top=top.min(r.storageCapacity().subtract(r.safetyStock()==null?ZERO:r.safetyStock()));
        var candidates=new ArrayList<EoqCosts>();
        BigDecimal prefix=ZERO;
        for(int i=0;i<r.tiers().size();i++) {
            var tier=r.tiers().get(i);
            if(i>0) {
                var prior=r.tiers().get(i-1);
                prefix=prefix.add(tier.from().subtract(prior.from()).multiply(prior.unitCost()));
            }
            BigDecimal intercept=r.discount()==Discount.INCREMENTAL?prefix.subtract(tier.from().multiply(tier.unitCost())):ZERO;
            BigDecimal low=minIndex.max(ceil(tier.from(),r.multiple()));
            BigDecimal high=floor(top,r.multiple());
            if(i+1<r.tiers().size()) high=high.min(ceil(r.tiers().get(i+1).from(),r.multiple()).subtract(BigDecimal.ONE));
            if(r.orderBudget()!=null) {
                var cash=r.orderBudget().subtract(r.orderingCost()).subtract(intercept);
                if(cash.signum()<0) continue;
                if(tier.unitCost().signum()>0) high=high.min(cash.divide(tier.unitCost().multiply(r.multiple()),0,RoundingMode.FLOOR));
            }
            if(low.compareTo(high)>0)continue;
            var stationary=r.annualDemand().multiply(r.orderingCost().add(intercept)).multiply(TWO)
                    .divide(r.holdingCost(),CALCULATION).sqrt(CALCULATION);
            for(var index:List.of(low,high,floor(stationary,r.multiple()).max(low).min(high),
                    ceil(stationary,r.multiple()).max(low).min(high))) {
                var q=index.multiply(r.multiple());
                if(feasible(r,q))candidates.add(costs(r,q));
            }
        }
        var assumptions=List.of("Constant annual demand, instantaneous replenishment and repeating order sizes; no stochastic stockout policy.",
                "Order budget includes one purchase lot and ordering charge. Storage limits the lot plus entered safety stock; unavailable safety stock is excluded from the capacity assumption.",
                "All-units discounts price the entire order at its qualifying tier. Incremental discounts price only units within each tier. Holding cost is explicitly fixed per unit per year.",
                "Lead-time demand is an average demand assumption. Reorder point is unavailable unless safety stock is explicitly supplied.");
        var best=candidates.stream().min(java.util.Comparator.comparing(EoqCosts::totalAnnual).thenComparing(EoqCosts::quantity)).orElse(null);
        var lead=r.leadDays()==null?null:r.annualDemand().multiply(BigDecimal.valueOf(r.leadDays())).divide(BigDecimal.valueOf(365),CALCULATION);
        var reorder=lead==null||r.safetyStock()==null?null:lead.add(r.safetyStock());
        if(best==null)return new EoqResult(Status.INFEASIBLE,"No order multiple meets the specified bounds and budget.",root,null,null,null,lead,reorder,Map.of(),assumptions);
        var baseline=r.baseline()!=null&&feasible(r,r.baseline())?costs(r,r.baseline()):null;
        var used=new LinkedHashMap<String,BigDecimal>();
        used.put("Order quantity",best.quantity());
        used.put("Order budget used",best.purchasePerOrder().add(r.orderingCost()));
        if(r.storageCapacity()!=null)used.put("Modeled storage used",best.quantity().add(r.safetyStock()==null?ZERO:r.safetyStock()));
        return new EoqResult(Status.OPTIMAL,"Best feasible repeating lot verified over all price intervals and adjacent allowed quantities.",
                root,best,baseline,baseline==null?null:baseline.totalAnnual().subtract(best.totalAnnual()),lead,reorder,used,assumptions);
    }

    private static boolean feasible(EoqRequest r,BigDecimal q) {
        return q.signum()>0&&q.compareTo(r.minimum())>=0&&q.compareTo(new BigDecimal("1000000000"))<=0
                &&q.remainder(r.multiple()).signum()==0&&(r.maximum()==null||q.compareTo(r.maximum())<=0)
                &&(r.storageCapacity()==null||q.add(r.safetyStock()==null?ZERO:r.safetyStock()).compareTo(r.storageCapacity())<=0)
                &&(r.orderBudget()==null||purchase(r,q).add(r.orderingCost()).compareTo(r.orderBudget())<=0);
    }
    private static BigDecimal purchase(EoqRequest r,BigDecimal q) {
        BigDecimal result=ZERO;
        for(int i=0;i<r.tiers().size();i++) {
            var tier=r.tiers().get(i);
            if(q.compareTo(tier.from())<0)break;
            if(r.discount()==Discount.ALL_UNITS)result=q.multiply(tier.unitCost());
            else {
                BigDecimal end=i+1<r.tiers().size()?q.min(r.tiers().get(i+1).from()):q;
                result=result.add(end.subtract(tier.from()).multiply(tier.unitCost()));
            }
        }
        return result;
    }
    private static EoqCosts costs(EoqRequest r,BigDecimal q) {
        var frequency=r.annualDemand().divide(q,CALCULATION);
        var lot=purchase(r,q);
        var ordering=frequency.multiply(r.orderingCost(),CALCULATION);
        var holding=r.holdingCost().multiply(q).divide(TWO);
        var buying=frequency.multiply(lot,CALCULATION);
        return new EoqCosts(q,lot,ordering,holding,buying,ordering.add(holding).add(buying),frequency);
    }
    private static BigDecimal ceil(BigDecimal a,BigDecimal b){return a.divide(b,0,RoundingMode.CEILING);}
    private static BigDecimal floor(BigDecimal a,BigDecimal b){return a.divide(b,0,RoundingMode.FLOOR);}
}
