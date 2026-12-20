package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.Function;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import static com.distribumind.modules.optimization.RiskPlanningModels.*;
import static com.distribumind.modules.optimization.OptimizationModel.*;
import static com.distribumind.modules.optimization.ProblemValidation.*;
import static java.math.BigDecimal.ZERO;
import static java.math.BigDecimal.ONE;

@Service
@PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
public class RiskPlanningService {
    private final OptimizationService optimizer;
    private final AdvancedProcurementService procurement;
    public RiskPlanningService(OptimizationService optimizer,AdvancedProcurementService procurement){this.optimizer=optimizer;this.procurement=procurement;}
    private static final List<String> ASSUMPTIONS=List.of(
        "Single product and one planning horizon, with explicitly entered joint scenarios. Opening sellable availability excludes reservations.",
        "Paid first-stage quantities are shared across all scenarios. Orders arriving after the horizon consume budget and modeled lot storage but do not cover demand.",
        "Budget includes purchases, transport and fixed ordering charges. Storage is remaining capacity for new purchases including recourse, a conservative lot constraint.",
        "Contribution uses an explicit modeled benefit per fulfilled unit before modeled procurement cost, then deducts that procurement cost; it is not net profit. No probability is inferred from forecast confidence.");

    public StressResult stress(Plan plan){validate(plan,false,false);validateOrders(plan,plan.fixedOrders());return assess(plan,plan.fixedOrders(),Map.of(),false);}

    public SimulationResult simulate(SimulationRequest request){
        require(request!=null&&request.count()!=null&&request.count()>=100&&request.count()<=20000&&request.seed()!=null,"Choose 100 to 20,000 draws and an explicit seed.");
        var plan=request.plan();validate(plan,true,false);validateOrders(plan,plan.fixedOrders());
        var exact=assess(plan,plan.fixedOrders(),Map.of(),false);var rng=new Random(request.seed());int count=request.count();
        double[] demand=new double[count],cost=new double[count],unmet=new double[count],contribution=new double[count];int shortage=0,budget=0,capacity=0;
        var cumulative=new double[plan.scenarios().size()];BigDecimal total=ZERO;
        for(int i=0;i<cumulative.length;i++){total=total.add(plan.scenarios().get(i).probability());cumulative[i]=total.doubleValue();}
        for(int i=0;i<count;i++){
            double sample=rng.nextDouble();int at=0;while(at<cumulative.length-1&&sample>=cumulative[at])at++;
            var value=exact.outcomes().get(at);demand[i]=value.demand().doubleValue();cost[i]=value.cost().doubleValue();unmet[i]=value.unmet().doubleValue();contribution[i]=value.contribution().doubleValue();
            if(value.unmet().signum()>0)shortage++;if(value.exceedsBudget())budget++;if(value.exceedsStorage()||value.exceedsSupply())capacity++;
        }
        return new SimulationResult(count,request.seed(),summary(demand),summary(cost),summary(unmet),summary(contribution),rate(shortage,count),rate(budget,count),rate(capacity,count),exact.exact(),List.of(
                "Seeded Java pseudo-random sampling of the complete joint discrete scenario distribution; no fitted probability distribution.",
                "Each draw uses one entire scenario, preserving dependencies between demand, price, lead time and capacity as entered. Draws are independent conditional on these assumptions.",
                "Quantiles use linear interpolation of ordered draws; standard deviation is population SD. Simulated ranges are not calibrated forecast prediction intervals."));
    }

    public OptimizationResult robust(Plan plan){validate(plan,false,false);return optimize(plan,false);}
    public OptimizationResult stochastic(Plan plan){validate(plan,true,true);return optimize(plan,true);}

    public RedistributionRisk redistribution(RedistributionRequest request){
        require(request!=null&&request.base()!=null,"Enter a redistribution plan.");rows(request.scenarios(),1,8,"redistribution scenarios");
        var base=request.base();var validated=procurement.rebalance(base);
        require(validated.solver().status()==Status.OPTIMAL||validated.solver().status()==Status.FEASIBLE,"Base redistribution plan has no verified solution.");
        var transfers=request.fixedTransfers()==null?validated.transfers():request.fixedTransfers();rows(transfers,0,24,"fixed transfers");
        var sites=new LinkedHashMap<String,AdvancedProcurementModels.Site>();base.sites().forEach(site->sites.put(site.name(),site));
        var lanes=new LinkedHashMap<String,AdvancedProcurementModels.Lane>();base.lanes().forEach(lane->lanes.put(lane.source()+"\u0000"+lane.destination(),lane));
        var laneTotals=new LinkedHashMap<String,BigDecimal>();var outgoing=new LinkedHashMap<String,BigDecimal>();var incoming=new LinkedHashMap<String,BigDecimal>();
        for(var transfer:transfers){nonnegative(transfer.quantity(),"Fixed transfer quantity",base.integer());var key=transfer.source()+"\u0000"+transfer.destination();require(lanes.containsKey(key),"Fixed transfer lane is ineligible.");laneTotals.merge(key,transfer.quantity(),BigDecimal::add);outgoing.merge(transfer.source(),transfer.quantity(),BigDecimal::add);incoming.merge(transfer.destination(),transfer.quantity(),BigDecimal::add);}
        for(var row:laneTotals.entrySet())require(row.getValue().compareTo(lanes.get(row.getKey()).capacity())<=0,"Fixed transfer exceeds original lane capacity.");
        for(var site:sites.values()){var surplus=site.available().subtract(site.demand()).subtract(site.buffer()).max(ZERO);require(outgoing.getOrDefault(site.name(),ZERO).compareTo(surplus)<=0,"Fixed transfer violates original source buffer.");require(incoming.getOrDefault(site.name(),ZERO).signum()==0||outgoing.getOrDefault(site.name(),ZERO).signum()==0,"Fixed transfers cannot form chains or circular movements.");var deficit=site.demand().add(site.buffer()).subtract(site.available()).subtract(site.authorizedIncoming()).max(ZERO);require(incoming.getOrDefault(site.name(),ZERO).compareTo(deficit)<=0,"Fixed transfer exceeds original destination deficit.");}
        var outcomes=new ArrayList<RedistributionOutcome>();var names=new HashSet<String>();
        for(var scenario:request.scenarios()){
            unique(names,scenario.name(),"stress scenario");require(scenario.demand()!=null&&scenario.demand().keySet().equals(sites.keySet()),"Enter demand for every site.");nonnegative(scenario.laneCapacityFactor(),"Capacity factor",false);nonnegative(scenario.transportCostFactor(),"Transport cost factor",false);
            BigDecimal cost=ZERO,unmet=ZERO;boolean source=false,capacity=false;var balances=new ArrayList<AdvancedProcurementModels.SiteBalance>();
            for(var row:laneTotals.entrySet()){var lane=lanes.get(row.getKey());cost=cost.add(row.getValue().multiply(lane.cost()).multiply(scenario.transportCostFactor()));capacity|=row.getValue().compareTo(lane.capacity().multiply(scenario.laneCapacityFactor()))>0;}
            for(var site:sites.values()){
                var demand=scenario.demand().get(site.name());nonnegative(demand,"Site demand",false);var sent=outgoing.getOrDefault(site.name(),ZERO);var received=incoming.getOrDefault(site.name(),ZERO);
                source|=sent.compareTo(site.available().subtract(demand).subtract(site.buffer()).max(ZERO))>0;
                var balance=site.available().add(site.authorizedIncoming()).add(received).subtract(sent).subtract(demand);var shortage=site.buffer().subtract(balance).max(ZERO);unmet=unmet.add(shortage);balances.add(new AdvancedProcurementModels.SiteBalance(site.name(),balance,shortage));
            }
            outcomes.add(new RedistributionOutcome(scenario.name(),unmet,cost,source,capacity,balances));
        }
        return new RedistributionRisk(transfers,outcomes,List.of("Fixed Phase 1 transfer quantities are evaluated under explicit alternate demands and lane factors. Source buffer and capacity breaches are warnings, not feasible recommendations.","Future receipts do not finance present outbound transfer capacity. Negative projected balances indicate unmet demand. All values are advisory planning assumptions."));
    }

    public Plan authorized(ErpPlan request){
        require(request!=null&&request.productId()!=null&&request.warehouseId()!=null&&request.plan()!=null,"Choose authorized product and warehouse.");
        var data=procurement.context(request.productId());var row=data.stock().stream().filter(site->site.id().equals(request.warehouseId())).findFirst().orElseThrow(()->new IllegalArgumentException("Warehouse scope or availability unavailable."));
        require(row.available()!=null,"Available stock is unknown.");var p=request.plan();
        require(Objects.equals(p.unit(),data.unit())&&Objects.equals(p.integer(),data.integer()),"Product quantity unit and domain must match the ERP product.");
        rows(p.scenarios(),1,8,"scenarios");require(row.confirmedUnreserved()!=null,"Confirmed unreserved commitments are unavailable.");
        var scenarios=p.scenarios().stream().map(s->{nonnegative(s.demand(),"Demand",false);return new ScenarioInput(s.name(),s.probability(),s.demand().max(row.confirmedUnreserved()),s.budget(),s.storage(),s.horizonDays(),s.terms(),s.recourseCapacity(),s.recoursePrice(),s.shortagePenalty(),s.maximumUnmet(),s.contributionPerServedUnit());}).toList();
        return new Plan(data.unit(),data.integer(),row.available(),p.suppliers(),scenarios,p.fixedOrders());
    }

    private OptimizationResult optimize(Plan plan,boolean stochastic){
        var solved=solve(plan,stochastic);var baselinePlan=new Plan(plan.unit(),plan.integer(),plan.openingAvailable(),plan.suppliers(),List.of(plan.scenarios().get(0)),null);
        Map<String,BigDecimal> baselineOrders=plan.fixedOrders();
        if(baselineOrders!=null)validateOrders(plan,baselineOrders);
        else {
            var base=solve(baselinePlan,false);if(base.result().objective()!=null)baselineOrders=orders(baselinePlan,base.result());
        }
        var baseline=baselineOrders==null?null:assess(plan,baselineOrders,Map.of(),false);
        if(solved.result().objective()==null)return new OptimizationResult(solved.result(),Map.of(),null,baselineOrders,baseline,null,ASSUMPTIONS);
        var orders=orders(plan,solved.result());var recourse=new LinkedHashMap<String,BigDecimal>();
        if(stochastic)for(int i=0;i<plan.scenarios().size();i++)recourse.put(plan.scenarios().get(i).name(),solved.result().assignments().get(plan.suppliers().size()*2+i*2).quantity());
        var assessment=assess(plan,orders,recourse,stochastic);
        if(assessment.outcomes().stream().anyMatch(outcome->!outcome.feasible()))return new OptimizationResult(Result.status(Status.NO_SOLUTION,"Plan failed independent scenario feasibility verification."),Map.of(),null,baselineOrders,baseline,null,ASSUMPTIONS);
        BigDecimal expected=stochastic?weighted(assessment.outcomes(),Outcome::economicCost):assessment.outcomes().stream().map(Outcome::cost).max(BigDecimal::compareTo).orElseThrow();
        if(solved.result().status()==Status.OPTIMAL&&!SolutionVerifier.agrees(expected,solved.result().objective()))return new OptimizationResult(Result.status(Status.NO_SOLUTION,"Verified scenario objective did not match solver."),Map.of(),null,baselineOrders,baseline,null,ASSUMPTIONS);
        var extra=baseline==null?null:assessment.outcomes().get(0).cost().subtract(baseline.outcomes().get(0).cost());
        var notes=new ArrayList<>(ASSUMPTIONS);notes.add(stochastic?"First-stage order lots are nonanticipative. Recourse quantities may vary by scenario and are assumed available within the horizon at entered prices. Explicit shortage penalty applies to unmet demand. Expected economic cost uses entered scenario probabilities.":"Minimize maximum procurement cost while enforcing every listed scenario's budget, storage, eligibility, supply, and full demand coverage. No recourse. Protection is limited to the modeled set.");
        notes.add("Base protection cost is first scenario procurement spend difference. An explicitly supplied baseline is assessed as entered, including infeasibility and shortages.");
        return new OptimizationResult(solved.result(),orders,assessment,baselineOrders,baseline,extra,List.copyOf(notes));
    }
    private record SolveResult(Result result){}
    private SolveResult solve(Plan plan,boolean stochastic){
        var model=new Model();Map<Integer,BigDecimal> objective=new LinkedHashMap<>();
        for(var s:plan.suppliers()){
            var cap=plan.scenarios().stream().map(v->v.terms().get(s.name()).capacity()).min(BigDecimal::compareTo).orElseThrow();
            var upper=s.eligible()?cap.divide(s.multiple(),0,RoundingMode.FLOOR):ZERO;
            var minimum=s.minimum().divide(s.multiple(),0,RoundingMode.CEILING).max(ONE);
            int x=model.variable(s.name()+" lots",upper,true),y=model.variable(s.name()+" active",upper.compareTo(minimum)>=0?ONE:ZERO,true);
            model.row(s.name()+" activation max",Map.of(x,ONE,y,upper.negate()),null,ZERO);
            model.row(s.name()+" activation min",Map.of(x,ONE,y,minimum.negate()),ZERO,null);
        }
        if(stochastic)for(var s:plan.scenarios()){
            model.variable("Recourse "+s.name(),s.recourseCapacity(),plan.integer());model.variable("Unmet "+s.name(),s.maximumUnmet(),false);
        }
        int z=stochastic?-1:model.variable("Worst modeled cost",new BigDecimal("1000000000"),false);
        if(!stochastic)objective.put(z,ONE);
        for(int k=0;k<plan.scenarios().size();k++){
            var scenario=plan.scenarios().get(k);Map<Integer,BigDecimal> spend=new LinkedHashMap<>(),storage=new LinkedHashMap<>(),arrival=new LinkedHashMap<>();
            for(int i=0;i<plan.suppliers().size();i++){
                var s=plan.suppliers().get(i);var t=scenario.terms().get(s.name());int x=i*2,y=x+1;
                spend.put(x,t.price().add(t.transportPerUnit()).multiply(s.multiple()));spend.put(y,s.fixedCost());storage.put(x,s.multiple());
                if(t.leadDays()<=scenario.horizonDays())arrival.put(x,s.multiple());
            }
            Map<Integer,BigDecimal> economic=new LinkedHashMap<>(spend);
            if(stochastic){int r=plan.suppliers().size()*2+k*2,u=r+1;spend.put(r,scenario.recoursePrice());economic.put(r,scenario.recoursePrice());economic.put(u,scenario.shortagePenalty());storage.put(r,ONE);arrival.put(r,ONE);arrival.put(u,ONE);}
            model.row("Budget "+scenario.name(),spend,null,scenario.budget());model.row("Storage "+scenario.name(),storage,null,scenario.storage());
            model.row("Demand "+scenario.name(),arrival,scenario.demand().subtract(plan.openingAvailable()).max(ZERO),null);
            if(stochastic){for(var e:economic.entrySet())objective.merge(e.getKey(),e.getValue().multiply(scenario.probability()),BigDecimal::add);}
            else {economic.put(z,ONE.negate());model.row("Worst cost "+scenario.name(),economic,null,ZERO);}
        }
        var vars=new ArrayList<Variable>();for(int i=0;i<model.variables.size();i++){var v=model.variables.get(i);vars.add(new Variable(v.name(),objective.getOrDefault(i,ZERO).stripTrailingZeros(),v.lower(),v.upper(),v.integer()));}
        return new SolveResult(optimizer.solve(new OptimizationModel.Scenario(Type.LINEAR,"product units","EGP",new LinearProblem(Goal.MINIMIZE,vars,model.constraints()),null,null,null)));
    }

    private static Map<String,BigDecimal> orders(Plan plan,Result result){var values=new LinkedHashMap<String,BigDecimal>();for(int i=0;i<plan.suppliers().size();i++){var supplier=plan.suppliers().get(i);values.put(supplier.name(),result.assignments().get(i*2).quantity().multiply(supplier.multiple()));}return values;}
    private static StressResult assess(Plan plan,Map<String,BigDecimal> orders,Map<String,BigDecimal> recourses,boolean stochastic){
        var outcomes=new ArrayList<Outcome>();
        for(var s:plan.scenarios()){
            BigDecimal cost=ZERO,arrived=ZERO,storage=ZERO;boolean supply=false,late=false;
            for(var supplier:plan.suppliers()){
                var q=orders.get(supplier.name());var t=s.terms().get(supplier.name());storage=storage.add(q);cost=cost.add(q.multiply(t.price().add(t.transportPerUnit())));if(q.signum()>0)cost=cost.add(supplier.fixedCost());
                supply|=q.compareTo(t.capacity())>0||q.signum()>0&&!supplier.eligible();if(t.leadDays()<=s.horizonDays())arrived=arrived.add(q);else late|=q.signum()>0;
            }
            var recourse=recourses.getOrDefault(s.name(),ZERO);if(stochastic){storage=storage.add(recourse);cost=cost.add(recourse.multiply(s.recoursePrice()));supply|=recourse.compareTo(s.recourseCapacity())>0;}
            var unmet=s.demand().subtract(plan.openingAvailable()).subtract(arrived).subtract(recourse).max(ZERO);var economic=stochastic?cost.add(unmet.multiply(s.shortagePenalty())):cost;
            var contribution=s.demand().subtract(unmet).multiply(s.contributionPerServedUnit()).subtract(cost);
            boolean budget=cost.compareTo(s.budget())>0,space=storage.compareTo(s.storage())>0,covered=unmet.signum()==0;
            boolean feasible=!budget&&!space&&!supply&&(stochastic?unmet.compareTo(s.maximumUnmet())<=0:covered);
            outcomes.add(new Outcome(s.name(),s.probability(),s.demand(),arrived,recourse,unmet,cost,economic,contribution,s.budget(),storage,budget,space,supply,late,covered,feasible));
        }
        Exact exact=null;if(plan.scenarios().stream().allMatch(s->s.probability()!=null))exact=new Exact(weighted(outcomes,Outcome::demand),weighted(outcomes,Outcome::unmet),weighted(outcomes,o->o.unmet().signum()>0?ONE:ZERO),weighted(outcomes,o->o.exceedsBudget()?ONE:ZERO),weighted(outcomes,o->o.exceedsStorage()||o.exceedsSupply()?ONE:ZERO),weighted(outcomes,Outcome::cost),weighted(outcomes,Outcome::contribution));
        return new StressResult(outcomes,exact,outcomes.stream().map(Outcome::unmet).max(BigDecimal::compareTo).orElseThrow(),outcomes.stream().map(Outcome::cost).max(BigDecimal::compareTo).orElseThrow(),ASSUMPTIONS);
    }
    private static BigDecimal weighted(List<Outcome> rows,Function<Outcome,BigDecimal> f){return rows.stream().map(o->o.probability().multiply(f.apply(o))).reduce(ZERO,BigDecimal::add);}
    private static BigDecimal rate(int n,int count){return BigDecimal.valueOf(n).divide(BigDecimal.valueOf(count),MathContext.DECIMAL64);}
    private static Summary summary(double[] data){
        Arrays.sort(data);double mean=Arrays.stream(data).average().orElseThrow(),sd=Math.sqrt(Arrays.stream(data).map(x->(x-mean)*(x-mean)).average().orElseThrow());
        double low=data[0],high=data[data.length-1];int size=low==high?1:10;int[] bins=new int[size];for(double value:data){int i=size==1?0:Math.min(size-1,(int)((value-low)/(high-low)*size));bins[i]++;}
        var histogram=new ArrayList<Histogram>();for(int i=0;i<size;i++)histogram.add(new Histogram(decimal(low+(high-low)*i/size),decimal(low+(high-low)*(i+1)/size),bins[i]));
        return new Summary(decimal(mean),decimal(quantile(data,.5)),decimal(sd),decimal(quantile(data,.05)),decimal(quantile(data,.95)),decimal(low),decimal(high),histogram);
    }
    private static double quantile(double[] data,double p){double at=(data.length-1)*p;int i=(int)at;return data[i]+(data[Math.min(i+1,data.length-1)]-data[i])*(at-i);}
    private static BigDecimal decimal(double value){return BigDecimal.valueOf(value).round(MathContext.DECIMAL64);}
    private static void validate(Plan p,boolean probabilities,boolean recourse){
        require(p!=null&&p.integer()!=null,"Choose product quantity domain.");label(p.unit(),"Product unit");nonnegative(p.openingAvailable(),"Opening available",p.integer());rows(p.suppliers(),0,8,"suppliers");rows(p.scenarios(),1,8,"uncertainty scenarios");
        var names=new HashSet<String>();for(var supplier:p.suppliers()){
            unique(names,supplier.name(),"supplier");require(supplier.eligible()!=null,"Enter supplier eligibility.");nonnegative(supplier.minimum(),"Minimum order",p.integer());positive(supplier.multiple(),"Order multiple",p.integer());nonnegative(supplier.fixedCost(),"Fixed order cost",false);
        }
        var labels=new HashSet<String>();BigDecimal total=ZERO;int entered=0;
        for(var s:p.scenarios()){
            unique(labels,s.name(),"scenario");nonnegative(s.demand(),"Demand",false);nonnegative(s.budget(),"Budget",false);nonnegative(s.storage(),"Storage",false);number(s.contributionPerServedUnit(),"Contribution per served unit");require(s.horizonDays()!=null&&s.horizonDays()>=1&&s.horizonDays()<=365,"Horizon must be 1 to 365 days.");
            require(s.terms()!=null&&s.terms().keySet().equals(names),"Enter terms for each supplier in every scenario.");
            for(var terms:s.terms().values()){require(terms!=null,"Enter supplier terms.");nonnegative(terms.price(),"Price",false);nonnegative(terms.transportPerUnit(),"Transport",false);nonnegative(terms.capacity(),"Supply capacity",p.integer());require(terms.leadDays()!=null&&terms.leadDays()>=0&&terms.leadDays()<=365,"Enter lead days from 0 to 365.");}
            if(s.probability()!=null){nonnegative(s.probability(),"Probability",false);require(s.probability().compareTo(ONE)<=0,"Probability cannot exceed one.");total=total.add(s.probability());entered++;}
            if(recourse){nonnegative(s.recourseCapacity(),"Recourse capacity",p.integer());nonnegative(s.recoursePrice(),"Recourse price",false);nonnegative(s.maximumUnmet(),"Maximum unmet demand",false);nonnegative(s.shortagePenalty(),"Shortage penalty",false);require(s.maximumUnmet().signum()==0||s.shortagePenalty().signum()>0,"Permitted unmet demand requires positive explicit shortage penalty.");}
        }
        require(entered==0&&!probabilities||entered==p.scenarios().size()&&total.compareTo(ONE)==0,"Enter all scenario probabilities summing exactly to one, or omit all for stress/robust planning.");
    }
    private static void validateOrders(Plan plan,Map<String,BigDecimal> orders){
        require(orders!=null&&orders.keySet().equals(plan.suppliers().stream().map(Supplier::name).collect(java.util.stream.Collectors.toSet())),"Enter each supplier's fixed quantity, explicitly zero if unused.");
        for(var s:plan.suppliers()){var quantity=orders.get(s.name());nonnegative(quantity,"Order quantity",plan.integer());require(quantity.remainder(s.multiple()).signum()==0&&(quantity.signum()==0||quantity.compareTo(s.minimum())>=0),"Fixed plan violates order minimum or multiple.");}
    }
    private static final class Model {
        private record Row(String name,Map<Integer,BigDecimal> values,BigDecimal lower,BigDecimal upper){}
        final List<Variable> variables=new ArrayList<>();final List<Row> rows=new ArrayList<>();
        int variable(String name,BigDecimal upper,boolean integer){int index=variables.size();variables.add(new Variable(name,ZERO,ZERO,upper,integer));return index;}
        void row(String name,Map<Integer,BigDecimal> values,BigDecimal lower,BigDecimal upper){rows.add(new Row(name,Map.copyOf(values),lower,upper));}
        List<Constraint> constraints(){return rows.stream().map(r->new Constraint(r.name(),java.util.stream.IntStream.range(0,variables.size()).mapToObj(i->r.values().getOrDefault(i,ZERO).stripTrailingZeros()).toList(),r.lower(),r.upper())).toList();}
    }
}
