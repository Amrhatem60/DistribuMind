package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.Function;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import static com.distribumind.modules.optimization.ResourcePlanningModels.*;
import static com.distribumind.modules.optimization.OptimizationModel.*;
import static com.distribumind.modules.optimization.ProblemValidation.*;
import static java.math.BigDecimal.ZERO;
import static java.math.BigDecimal.ONE;

@Service
@PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
public class ResourcePlanningService {
    private final OptimizationService optimizer;
    private final AdvancedProcurementService procurement;
    public ResourcePlanningService(OptimizationService optimizer, AdvancedProcurementService procurement) {
        this.optimizer=optimizer; this.procurement=procurement;
    }

    public PlanResult capacity(CapacityPlan input) {
        require(input!=null&&input.objective()!=null,"Choose a planning objective.");
        var resources=index(input.resources(),Resource::name,1,12,"resource");
        var activities=index(input.activities(),Activity::name,1,24,"activity");
        var model=new Model();
        Map<String,Integer> quantities=new LinkedHashMap<>(), activations=new LinkedHashMap<>();
        Map<Integer,BigDecimal> costs=new LinkedHashMap<>(), benefit=new LinkedHashMap<>(), coverage=new LinkedHashMap<>();
        Map<String,Map<Integer,BigDecimal>> usage=new LinkedHashMap<>(), groups=new LinkedHashMap<>();
        resources.forEach((name,r)->{label(r.unit(),"resource unit");nonnegative(r.capacity(),"Resource capacity",false);usage.put(name,new LinkedHashMap<>());});
        for(var a:activities.values()) {
            label(a.unit(),"quantity unit"); require(a.domain()!=null&&a.eligible()!=null,"Choose domain and eligibility.");
            nonnegative(a.minimum(),"Minimum",false); nonnegative(a.maximum(),"Maximum",false);
            positive(a.multiple(),"Multiple",false); nonnegative(a.cost(),"Cost",false);nonnegative(a.fixedCost(),"Fixed cost",false);
            number(a.contribution(),"Contribution");nonnegative(a.coverage(),"Coverage",false);
            require(a.minimum().compareTo(a.maximum())<=0,"Minimum exceeds maximum.");
            require(a.use()!=null&&a.use().keySet().equals(resources.keySet()),"Enter every resource coefficient explicitly.");
            boolean discrete=a.domain()!=Domain.CONTINUOUS;
            require(discrete||a.multiple().compareTo(ONE)==0,"Continuous activity uses a unit multiple of 1.");
            require(a.domain()!=Domain.INDIVISIBLE||a.minimum().compareTo(a.maximum())==0&&a.multiple().compareTo(a.maximum())==0,
                    "Indivisible activity must have minimum, maximum and multiple equal to its total quantity.");
            var upper=discrete?a.maximum().divide(a.multiple(),0,RoundingMode.FLOOR):a.maximum();
            if(!a.eligible())upper=ZERO;
            int x=model.variable(a.name()+" quantity",ZERO,upper,discrete);
            quantities.put(a.name(),x);
            costs.put(x,a.cost().multiply(a.multiple()));benefit.put(x,a.contribution().multiply(a.multiple()));coverage.put(x,a.coverage().multiply(a.multiple()));
            for(var entry:a.use().entrySet()){nonnegative(entry.getValue(),"Resource use",false);usage.get(entry.getKey()).put(x,entry.getValue().multiply(a.multiple()));}
            if(a.minimum().signum()>0||a.fixedCost().signum()>0||a.exclusiveGroup()!=null){
                require(discrete||a.minimum().signum()>0,"Continuous activation requires a positive minimum quantity.");
                int y=model.variable(a.name()+" active",ZERO,a.eligible()?ONE:ZERO,true);activations.put(a.name(),y);costs.put(y,a.fixedCost());
                benefit.put(y,a.fixedCost().negate());
                model.row(a.name()+" activation",Map.of(x,ONE,y,upper.negate()),null,ZERO);
                var lower=discrete?a.minimum().divide(a.multiple(),0,RoundingMode.CEILING).max(ONE):a.minimum();
                model.row(a.name()+" minimum",Map.of(x,ONE,y,lower.negate()),ZERO,null);
                if(a.exclusiveGroup()!=null){label(a.exclusiveGroup(),"exclusive group");groups.computeIfAbsent(a.exclusiveGroup(),key->new LinkedHashMap<>()).put(y,ONE);}
            }
        }
        resources.forEach((name,r)->model.row("Resource "+name,usage.get(name),null,r.capacity()));
        groups.forEach((name,values)->model.row("Exclusive "+name,values,null,ONE));
        if(input.budget()!=null){nonnegative(input.budget(),"Budget",false);model.row("Purchasing budget",costs,null,input.budget());}
        if(input.minimumCoverage()!=null){nonnegative(input.minimumCoverage(),"Minimum coverage",false);model.row("Required coverage",coverage,input.minimumCoverage(),null);}
        Map<String,BigDecimal> baseline=null;
        if(input.baseline()!=null){
            require(input.baseline().keySet().equals(activities.keySet()),"Baseline requires every activity quantity.");baseline=new LinkedHashMap<>();
            for(var a:activities.values()){
                var q=input.baseline().get(a.name());nonnegative(q,"Baseline quantity",false);
                require(a.domain()==Domain.CONTINUOUS||q.remainder(a.multiple()).signum()==0,"Baseline violates purchase multiples.");
                baseline.put(model.variables.get(quantities.get(a.name())).name(),q.divide(a.multiple()));
                if(activations.containsKey(a.name()))baseline.put(model.variables.get(activations.get(a.name())).name(),q.signum()>0?ONE:ZERO);
            }
        }
        var result=solve(model,input.objective()==Objective.COST?Goal.MINIMIZE:Goal.MAXIMIZE,
                switch(input.objective()){case COST->costs;case CONTRIBUTION->benefit;case COVERAGE->coverage;},baseline);
        if(result.objective()==null)return empty(result);
        List<Decision> decisions=new ArrayList<>();
        for(var a:activities.values()){
            var q=result.assignments().get(quantities.get(a.name())).quantity().multiply(a.multiple());
            var fixed=activations.containsKey(a.name())?result.assignments().get(activations.get(a.name())).quantity().multiply(a.fixedCost()):ZERO;
            decisions.add(new Decision(a.name(),a.unit(),q,q.multiply(a.cost()).add(fixed),q.multiply(a.contribution()).subtract(fixed),q.multiply(a.coverage())));
        }
        return summarize(result,decisions);
    }

    public PlanResult load(LoadPlan input) {
        require(input!=null,"Enter load assumptions.");rows(input.items(),1,24,"load items");
        var resources=List.of(new Resource("Weight","kg",input.weightCapacity()),new Resource("Volume","m3",input.volumeCapacity()));
        var activities=new ArrayList<Activity>();
        for(var item:input.items()){
            require(item.indivisible()!=null,"Specify whether each item is indivisible.");positive(item.quantity(),"Item quantity",!item.indivisible());
            nonnegative(item.weight(),"Weight per unit",false);nonnegative(item.volume(),"Volume per unit",false);nonnegative(item.benefit(),"Benefit per unit",false);
            activities.add(new Activity(item.name(),item.unit(),item.indivisible()?Domain.INDIVISIBLE:Domain.LOTS,item.eligible(),
                    item.indivisible()?item.quantity():ZERO,item.quantity(),item.indivisible()?item.quantity():ONE,ZERO,ZERO,item.benefit(),ZERO,
                    Map.of("Weight",item.weight(),"Volume",item.volume()),null));
        }
        return capacity(new CapacityPlan(resources,activities,Objective.CONTRIBUTION,null,null,null));
    }

    public PlanResult assignment(AssignmentPlan input) {
        require(input!=null&&input.balanceWorkload()!=null,"Choose assignment objective.");
        var teams=index(input.teams(),Team::name,1,12,"resource");var tasks=index(input.tasks(),Task::name,1,20,"task");
        rows(input.matches(),1,60,"eligible-pair assumptions");var model=new Model();var keys=new HashSet<String>();
        Map<Integer,BigDecimal> costs=new LinkedHashMap<>(), priorities=new LinkedHashMap<>();
        Map<String,Map<Integer,BigDecimal>> loads=new LinkedHashMap<>(), counts=new LinkedHashMap<>(), assigned=new LinkedHashMap<>();
        teams.forEach((key,team)->{nonnegative(team.capacity(),"Workload capacity",false);require(team.maximumTasks()!=null&&team.maximumTasks()>=0&&team.maximumTasks()<=20,"Invalid task limit.");loads.put(key,new LinkedHashMap<>());counts.put(key,new LinkedHashMap<>());});
        tasks.forEach((key,task)->{nonnegative(task.workload(),"Task workload",false);nonnegative(task.priority(),"Task priority",false);require(task.mandatory()!=null,"Choose mandatory or optional.");assigned.put(key,new LinkedHashMap<>());});
        for(var match:input.matches()){
            require(teams.containsKey(match.team())&&tasks.containsKey(match.task())&&match.eligible()!=null,"Unknown assignment or eligibility.");
            require(keys.add(match.team()+"\u0000"+match.task()),"Duplicate assignment.");nonnegative(match.cost(),"Assignment cost",false);
            int x=model.variable("Pair "+keys.size(),ZERO,match.eligible()?ONE:ZERO,true);var task=tasks.get(match.task());
            loads.get(match.team()).put(x,task.workload());counts.get(match.team()).put(x,ONE);assigned.get(match.task()).put(x,ONE);costs.put(x,match.cost());priorities.put(x,task.priority());
        }
        teams.forEach((key,team)->{model.row("Workload "+key,loads.get(key),null,team.capacity());model.row("Task count "+key,counts.get(key),null,BigDecimal.valueOf(team.maximumTasks()));});
        tasks.forEach((key,task)->model.row("Task "+key,assigned.get(key),task.mandatory()?ONE:ZERO,ONE));
        var first=solve(model,Goal.MAXIMIZE,priorities,null);if(first.status()!=Status.OPTIMAL)return empty(first);
        model.row("Selected priority",priorities,first.objective(),first.objective());
        if(input.balanceWorkload()){
            int max=model.variable("Peak workload",ZERO,new BigDecimal("1000000000"),false);
            loads.forEach((key,load)->{var row=new LinkedHashMap<>(load);row.put(max,ONE.negate());model.row("Peak "+key,row,null,ZERO);});
            var balanced=solve(model,Goal.MINIMIZE,Map.of(max,ONE),null);if(balanced.status()!=Status.OPTIMAL)return empty(balanced);
            model.row("Minimum peak",Map.of(max,ONE),null,balanced.objective());
        }
        var result=solve(model,Goal.MINIMIZE,costs,null);if(result.objective()==null)return empty(result);
        List<Decision> decisions=new ArrayList<>();int i=0;
        for(var match:input.matches()) {var x=result.assignments().get(i++).quantity();decisions.add(new Decision(match.team()+" / "+match.task(),"task",x,x.multiply(match.cost()),ZERO,x.multiply(tasks.get(match.task()).priority())));}
        return summarize(result,decisions);
    }

    public PlanResult transport(TransportPlan input){
        require(input!=null,"Enter distribution assumptions.");
        var products=index(input.products(),Product::name,1,8,"product");var routes=index(input.routes(),ResourcePlanningModels.Route::name,1,12,"route");
        rows(input.stocks(),1,24,"stock rows");rows(input.demands(),1,24,"demand rows");rows(input.offers(),1,40,"route product offers");
        var model=new Model();Map<Integer,BigDecimal> costs=new LinkedHashMap<>();
        Map<String,Map<Integer,BigDecimal>> supply=new LinkedHashMap<>(), demand=new LinkedHashMap<>(), weights=new LinkedHashMap<>(), volumes=new LinkedHashMap<>();
        var stocks=new LinkedHashMap<String,Stock>();var demands=new LinkedHashMap<String,Requirement>();
        for(var p:products.values()){label(p.unit(),"product unit");require(p.integer()!=null,"Specify product quantity domain.");nonnegative(p.weight(),"Unit weight",false);nonnegative(p.volume(),"Unit volume",false);}
        for(var s:input.stocks()){label(s.origin(),"Origin");require(products.containsKey(s.product()),"Unknown stock product.");nonnegative(s.available(),"Stock",products.get(s.product()).integer());var k=key(s.origin(),s.product());require(stocks.putIfAbsent(k,s)==null,"Duplicate stock.");supply.put(k,new LinkedHashMap<>());}
        for(var d:input.demands()){label(d.destination(),"Destination");require(products.containsKey(d.product()),"Unknown demand product.");nonnegative(d.quantity(),"Demand",products.get(d.product()).integer());var k=key(d.destination(),d.product());require(demands.putIfAbsent(k,d)==null,"Duplicate demand.");demand.put(k,new LinkedHashMap<>());}
        for(var r:routes.values()){label(r.origin(),"Origin");label(r.destination(),"Destination");nonnegative(r.weightCapacity(),"Route weight capacity",false);nonnegative(r.volumeCapacity(),"Route volume capacity",false);nonnegative(r.fixedCost(),"Route fixed charge",false);weights.put(r.name(),new LinkedHashMap<>());volumes.put(r.name(),new LinkedHashMap<>());}
        var offerKeys=new HashSet<String>();Map<String,Integer> chosen=new LinkedHashMap<>();
        for(var o:input.offers()){
            var r=routes.get(o.route());var p=products.get(o.product());require(r!=null&&p!=null&&o.eligible()!=null,"Unknown route/product or eligibility.");nonnegative(o.costPerUnit(),"Transport cost per product unit",false);
            var sk=key(r.origin(),p.name());var dk=key(r.destination(),p.name());require(stocks.containsKey(sk)&&demands.containsKey(dk),"Route product needs stock and destination demand.");
            var name=key(r.name(),p.name());require(offerKeys.add(name),"Duplicate route product.");
            var cap=stocks.get(sk).available().min(demands.get(dk).quantity());int x=model.variable("Shipment "+offerKeys.size(),ZERO,o.eligible()?cap:ZERO,p.integer());chosen.put(name,x);
            costs.put(x,o.costPerUnit());supply.get(sk).put(x,ONE);demand.get(dk).put(x,ONE);weights.get(r.name()).put(x,p.weight());volumes.get(r.name()).put(x,p.volume());
        }
        Map<String,Integer> active=new LinkedHashMap<>();
        for(var r:routes.values()){
            model.row("Weight "+r.name(),weights.get(r.name()),null,r.weightCapacity());model.row("Volume "+r.name(),volumes.get(r.name()),null,r.volumeCapacity());
            if(r.fixedCost().signum()>0){int y=model.variable("Route "+active.size()+" active",ZERO,ONE,true);active.put(r.name(),y);costs.put(y,r.fixedCost());
                for(var o:input.offers())if(o.route().equals(r.name())){int x=chosen.get(key(r.name(),o.product()));model.row("Activate shipment "+x,Map.of(x,ONE,y,model.variables.get(x).upper().negate()),null,ZERO);}}
        }
        int seq=0;for(var e:stocks.entrySet())model.row("Stock "+(++seq)+" "+e.getValue().product(),supply.get(e.getKey()),null,e.getValue().available());
        seq=0;for(var e:demands.entrySet())model.row("Demand "+(++seq)+" "+e.getValue().product(),demand.get(e.getKey()),e.getValue().quantity(),e.getValue().quantity());
        Map<String,BigDecimal> baseline=null;
        if(input.baseline()!=null){require(input.baseline().keySet().equals(model.variables.stream().map(Variable::name).collect(java.util.stream.Collectors.toSet())),"Provide a baseline for every shipment and activation variable.");baseline=input.baseline();}
        var result=solve(model,Goal.MINIMIZE,costs,baseline);if(result.objective()==null)return empty(result);
        List<Decision> decisions=new ArrayList<>();
        for(var o:input.offers()){var q=result.assignments().get(chosen.get(key(o.route(),o.product()))).quantity();var r=routes.get(o.route());decisions.add(new Decision(r.origin()+" / "+r.destination()+" / "+o.product(),products.get(o.product()).unit(),q,q.multiply(o.costPerUnit()),ZERO,ZERO));}
        active.forEach((name,index)->{var x=result.assignments().get(index).quantity();decisions.add(new Decision(name+" fixed charge","shipment",x,x.multiply(routes.get(name).fixedCost()),ZERO,ZERO));});
        return summarize(result,decisions);
    }
    private static String key(String first,String second){return first+"\u0000"+second;}

    public List<PlanResult> compare(ScenarioComparison request){
        require(request!=null&&(request.capacityPlans()!=null)!=(request.transportPlans()!=null),"Choose one type of comparable scenario.");
        if(request.capacityPlans()!=null){rows(request.capacityPlans(),2,3,"capacity alternatives");return request.capacityPlans().stream().map(this::capacity).toList();}
        rows(request.transportPlans(),2,3,"transport alternatives");return request.transportPlans().stream().map(this::transport).toList();
    }

    public List<PlanResult> strategies(Strategies request){
        require(request!=null&&request.plan()!=null,"Enter a base plan.");rows(request.coverageThresholds(),1,5,"coverage thresholds");
        var p=request.plan();return request.coverageThresholds().stream().map(t->{nonnegative(t,"Coverage requirement",false);return capacity(new CapacityPlan(p.resources(),p.activities(),Objective.COST,p.budget(),p.minimumCoverage()==null?t:t.max(p.minimumCoverage()),p.baseline()));}).toList();
    }

    public PlanResult erpTransport(ErpTransport request){
        require(request!=null&&request.plan()!=null,"Enter distribution inputs.");rows(request.bindings(),1,24,"ERP stock bindings");
        var p=request.plan();var products=index(p.products(),Product::name,1,8,"product");var stock=new ArrayList<Stock>();var identities=new HashSet<String>();
        Map<String,UUID> productIds=new HashMap<>(),warehouseIds=new HashMap<>();Map<UUID,String> productNames=new HashMap<>(),warehouseNames=new HashMap<>();
        for(var b:request.bindings()){
            require(b.productId()!=null&&b.warehouseId()!=null&&identities.add(key(b.productId().toString(),b.warehouseId().toString())),"Duplicate ERP stock identity.");
            label(b.product(),"Product label");label(b.origin(),"Origin label");
            require(productIds.computeIfAbsent(b.product(),k->b.productId()).equals(b.productId())&&productNames.computeIfAbsent(b.productId(),k->b.product()).equals(b.product()),"Product labels must map one-to-one to ERP identities.");
            require(warehouseIds.computeIfAbsent(b.origin(),k->b.warehouseId()).equals(b.warehouseId())&&warehouseNames.computeIfAbsent(b.warehouseId(),k->b.origin()).equals(b.origin()),"Origin labels must map one-to-one to warehouse identities.");
            var evidence=procurement.context(b.productId());var product=products.get(b.product());
            require(product!=null&&product.unit().equals(evidence.unit())&&product.integer()!=null&&product.integer()==evidence.integer(),"Product and quantity unit must match ERP context.");
            var site=evidence.stock().stream().filter(row->row.id().equals(b.warehouseId())).findFirst().orElseThrow(()->new IllegalArgumentException("Warehouse data unavailable."));
            require(site.available()!=null,"Available stock is unknown.");stock.add(new Stock(b.origin(),b.product(),site.available()));
        }
        return transport(new TransportPlan(p.products(),stock,p.demands(),p.routes(),p.offers(),p.baseline()));
    }

    public PlanResult erpCapacity(ErpCapacity request){
        require(request!=null&&request.plan()!=null&&request.productId()!=null&&request.warehouseId()!=null,"Choose product and warehouse.");
        var context=procurement.context(request.productId());
        var stock=context.stock().stream().filter(s->s.id().equals(request.warehouseId())).findFirst().orElseThrow(()->new IllegalArgumentException("Warehouse availability is unknown or outside scope."));
        require(stock.available()!=null,"Available inventory is unknown.");
        var p=request.plan();require(p.activities()!=null&&p.activities().size()==1,"ERP-linked product capacity requires one activity.");
        var a=p.activities().get(0);require(a!=null&&Objects.equals(a.name(),request.activity())&&Objects.equals(a.unit(),context.unit()),"Product activity and unit must match ERP context.");
        nonnegative(a.maximum(),"Maximum",false);positive(a.multiple(),"Multiple",false);
        require(!context.integer()||a.domain()!=Domain.CONTINUOUS&&a.multiple().stripTrailingZeros().scale()<=0,"Whole-unit product requires discrete quantities.");
        var constrained=new Activity(a.name(),a.unit(),a.domain(),a.eligible(),a.minimum(),a.maximum().min(stock.available()),a.multiple(),a.cost(),a.fixedCost(),a.contribution(),a.coverage(),a.use(),a.exclusiveGroup());
        return capacity(new CapacityPlan(p.resources(),List.of(constrained),p.objective(),p.budget(),p.minimumCoverage(),p.baseline()));
    }

    private Result solve(Model model,Goal goal,Map<Integer,BigDecimal> objective,Map<String,BigDecimal> baseline){
        var variables=new ArrayList<Variable>();for(int i=0;i<model.variables.size();i++){var v=model.variables.get(i);variables.add(new Variable(v.name(),objective.getOrDefault(i,ZERO),v.lower(),v.upper(),v.integer()));}
        return optimizer.solve(new Scenario(Type.LINEAR,"planning quantities","modeled objective",new LinearProblem(goal,variables,model.constraints()),null,null,baseline));
    }
    private static PlanResult empty(Result result){return new PlanResult(result,List.of(),null,null,null);}
    private static PlanResult summarize(Result result,List<Decision> decisions){return new PlanResult(result,decisions,sum(decisions,Decision::cost),sum(decisions,Decision::contribution),sum(decisions,Decision::coverage));}
    private static BigDecimal sum(List<Decision> rows,Function<Decision,BigDecimal> field){return rows.stream().map(field).reduce(ZERO,BigDecimal::add);}
    private static <T> Map<String,T> index(List<T> list,Function<T,String> name,int min,int max,String kind){
        rows(list,min,max,kind+" rows");Map<String,T> map=new LinkedHashMap<>();for(var item:list){var key=name.apply(item);label(key,kind);require(map.putIfAbsent(key,item)==null,"Duplicate "+kind+".");}return map;
    }
    private static final class Model {
        private record Row(String name,Map<Integer,BigDecimal> coefficients,BigDecimal lower,BigDecimal upper){}
        final List<Variable> variables=new ArrayList<>();final List<Row> rows=new ArrayList<>();
        int variable(String name,BigDecimal lower,BigDecimal upper,boolean integer){int index=variables.size();variables.add(new Variable(name,ZERO,lower,upper,integer));return index;}
        void row(String name,Map<Integer,BigDecimal> values,BigDecimal lower,BigDecimal upper){rows.add(new Row(name,Map.copyOf(values),lower,upper));}
        List<Constraint> constraints(){return rows.stream().map(row->new Constraint(row.name(),java.util.stream.IntStream.range(0,variables.size()).mapToObj(i->row.coefficients().getOrDefault(i,ZERO)).toList(),row.lower(),row.upper())).toList();}
    }
}
