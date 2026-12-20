package com.distribumind.modules.optimization;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.distribumind.modules.optimization.AdvancedProcurementModels.*;
import static com.distribumind.modules.optimization.OptimizationModel.*;
import static com.distribumind.modules.optimization.ProblemValidation.*;

@Service
public class AdvancedProcurementService {
    private static final BigDecimal ZERO=BigDecimal.ZERO, ONE=BigDecimal.ONE;
    private final OptimizationService optimizer;
    private final JdbcTemplate jdbc;
    public AdvancedProcurementService(OptimizationService optimizer,JdbcTemplate jdbc){this.optimizer=optimizer;this.jdbc=jdbc;}

    @PreAuthorize("hasAnyRole('MANAGER','PURCHASING','SUPER_ADMIN')")
    public EoqResult eoq(EoqRequest request){return ConstrainedEoq.calculate(request);}

    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public PurchaseResult purchase(PurchaseRequest r) {
        require(r!=null,"Enter purchase assumptions.");
        rows(r.products(),1,8,"products"); rows(r.offers(),1,20,"offers");
        optional(r.budget(),"Budget"); optional(r.storageCapacity(),"Remaining storage capacity");
        require(r.deadlineDays()==null||r.deadlineDays()>=0&&r.deadlineDays()<=3650,"Deadline is outside the supported range.");
        var products=new LinkedHashMap<String,Product>();
        for(var p:r.products()){
            label(p.name(),"Product");label(p.unit(),"Unit");
            require(products.putIfAbsent(p.name(),p)==null,"Product names must be distinct.");
            nonnegative(p.demand(),"Demand",false);nonnegative(p.available(),"Available inventory",false);
            if(r.storageCapacity()!=null)positive(p.storagePerUnit(),"Storage per unit in shared measurement",false);
        }
        var builder=new Model();
        var keys=new HashSet<String>();
        for(int i=0;i<r.offers().size();i++){
            var offer=r.offers().get(i);
            label(offer.supplier(),"Supplier"); label(offer.provenance(),"Cost source");
            require(products.containsKey(offer.product()),"Offer must identify a selected product.");
            require(keys.add(offer.product()+"\n"+offer.supplier()),"Duplicate supplier/product offer.");
            nonnegative(offer.unitCost(),"Unit purchase price",false);nonnegative(offer.transportPerUnit(),"Unit logistics cost",false);
            nonnegative(offer.fixedOrderCost(),"Fixed charge for this offer",false);nonnegative(offer.capacity(),"Supply capacity",false);
            nonnegative(offer.minimum(),"Minimum order",false);positive(offer.multiple(),"Order multiple",false);
            require(offer.leadDays()==null||offer.leadDays()>=0&&offer.leadDays()<=3650,"Lead time outside supported range.");
            boolean eligible=offer.eligible()&&(r.deadlineDays()==null||offer.leadDays()!=null&&offer.leadDays()<=r.deadlineDays());
            builder.lot("Offer "+(i+1),offer.multiple(),offer.minimum(),eligible?offer.capacity():ZERO,
                    offer.unitCost().add(offer.transportPerUnit()),offer.fixedOrderCost());
        }
        for(var p:products.values()){
            var coefficients=new LinkedHashMap<Integer,BigDecimal>();
            for(int i=0;i<r.offers().size();i++)if(r.offers().get(i).product().equals(p.name()))coefficients.put(i*2,r.offers().get(i).multiple());
            var needed=p.demand().subtract(p.available()).max(ZERO);
            builder.row("Demand "+p.name(),coefficients,needed,needed);
        }
        if(r.budget()!=null)builder.row("Purchasing budget",builder.objective(),null,r.budget());
        if(r.minimumActiveSuppliers()!=null){
            require(r.products().size()==1&&r.minimumActiveSuppliers()>0&&r.minimumActiveSuppliers()<=r.offers().size(),
                    "Minimum selected suppliers applies to single-product plans and cannot exceed offered suppliers.");
            var selected=new LinkedHashMap<Integer,BigDecimal>();
            for(int i=0;i<r.offers().size();i++)selected.put(i*2+1,ONE);
            builder.row("Minimum active suppliers",selected,BigDecimal.valueOf(r.minimumActiveSuppliers()),null);
        }
        if(r.storageCapacity()!=null){
            var capacity=new LinkedHashMap<Integer,BigDecimal>();
            for(int i=0;i<r.offers().size();i++){
                var offer=r.offers().get(i);
                capacity.put(i*2,offer.multiple().multiply(products.get(offer.product()).storagePerUnit()));
            }
            builder.row("Shared remaining storage",capacity,null,r.storageCapacity());
        }
        var baseline=r.baseline()==null?null:lotBaseline(builder,r.baseline(),r.offers().stream().map(Offer::multiple).toList());
        var solved=solve(builder,Goal.MINIMIZE,baseline);
        var orders=new ArrayList<Order>();
        BigDecimal purchase=ZERO, logistics=ZERO, fixed=ZERO;
        if(solved.objective()!=null)for(int i=0;i<r.offers().size();i++){
            var offer=r.offers().get(i);
            var quantity=solved.assignments().get(i*2).quantity().multiply(offer.multiple());
            if(quantity.signum()==0)continue;
            var buying=quantity.multiply(offer.unitCost());var shipping=quantity.multiply(offer.transportPerUnit());
            purchase=purchase.add(buying);logistics=logistics.add(shipping);fixed=fixed.add(offer.fixedOrderCost());
            orders.add(new Order(offer.product(),offer.supplier(),products.get(offer.product()).unit(),quantity,buying,shipping,
                    offer.fixedOrderCost(),offer.provenance(),offer.leadDays(),offer.paymentTerms()));
        }
        return new PurchaseResult(solved,orders,solved.objective()==null?null:purchase,solved.objective()==null?null:logistics,
                solved.objective()==null?null:fixed,solved.objective(),List.of(
                "Hard demand satisfaction by product. Existing available quantity is deducted once. Product quantities stay in their own units.",
                "Eligibility, rates, capacity, terms and lead times are explicit assumptions; unknown lead times are excluded when a deadline is enforced.",
                "Fixed ordering charge applies separately to each selected supplier-product offer. Shared storage uses an explicit common measurement and remaining capacity for new purchases.",
                "Budget covers modeled purchase, transport and fixed charges. Payment terms are context; no invented financing cost or supplier reliability."));
    }

    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public PeriodResult periods(PeriodRequest r){
        require(r!=null,"Enter period assumptions.");label(r.unit(),"Unit");rows(r.periods(),1,13,"periods");
        require(r.leadPeriods()>=0&&r.leadPeriods()<=r.periods().size(),"Lead time must be a whole number of periods within the horizon.");
        nonnegative(r.openingAvailable(),"Opening available",false);nonnegative(r.unitCost(),"Unit cost",false);
        nonnegative(r.holdingPerPeriod(),"Ending inventory holding cost per period",false);
        nonnegative(r.orderingCost(),"Order charge",false);nonnegative(r.minimum(),"Minimum order",false);
        positive(r.multiple(),"Order multiple",false);nonnegative(r.endingBuffer(),"Ending buffer",false);
        optional(r.budget(),"Budget");optional(r.storageCapacity(),"Storage capacity");
        var names=new HashSet<String>();
        var demand=new ArrayList<BigDecimal>();
        var builder=new Model();
        int size=r.periods().size();
        for(int i=0;i<size;i++){
            var p=r.periods().get(i);unique(names,p.label(),"period");
            nonnegative(p.demand(),"Demand",false);nonnegative(p.confirmedUnreserved(),"Unreserved confirmed commitments",false);
            nonnegative(p.authorizedIncoming(),"Authorized scheduled receipts",false);nonnegative(p.purchaseCapacity(),"Purchase capacity",false);
            demand.add(r.demandIncludesCommitments()?p.demand().max(p.confirmedUnreserved()):p.demand().add(p.confirmedUnreserved()));
            builder.lot("Order "+(i+1),r.multiple(),r.minimum(),i+r.leadPeriods()<size?p.purchaseCapacity():ZERO,r.unitCost(),r.orderingCost());
        }
        for(int i=0;i<size;i++)builder.variable("End inventory "+(i+1),r.holdingPerPeriod(),
                i==size-1?r.endingBuffer():ZERO,r.storageCapacity(),false);
        for(int i=0;i<size;i++){
            var coefficients=new LinkedHashMap<Integer,BigDecimal>();
            coefficients.put(size*2+i,ONE);
            if(i>0)coefficients.put(size*2+i-1,ONE.negate());
            if(i>=r.leadPeriods())coefficients.put((i-r.leadPeriods())*2,r.multiple().negate());
            var right=r.periods().get(i).authorizedIncoming().subtract(demand.get(i)).add(i==0?r.openingAvailable():ZERO);
            builder.row("Inventory conservation "+(i+1),coefficients,right,right);
        }
        var budgetCoefficients=new LinkedHashMap<Integer,BigDecimal>();
        for(int i=0;i<size*2;i++)budgetCoefficients.put(i,builder.variables.get(i).objective());
        if(r.budget()!=null)builder.row("Budget for placed orders",budgetCoefficients,null,r.budget());
        Map<String,BigDecimal> baseline=null;
        if(r.baseline()!=null){
            baseline=lotBaseline(builder,r.baseline(),java.util.Collections.nCopies(size,r.multiple()));
            var balance=r.openingAvailable();
            for(int i=0;i<size;i++){
                balance=balance.add(r.periods().get(i).authorizedIncoming()).subtract(demand.get(i))
                        .add(i>=r.leadPeriods()?r.baseline().get(i-r.leadPeriods()):ZERO);
                baseline.put("End inventory "+(i+1),balance);
            }
        }
        var solved=solve(builder,Goal.MINIMIZE,baseline);
        var schedule=new ArrayList<Schedule>();
        BigDecimal purchase=ZERO,ordering=ZERO,holding=ZERO;
        if(solved.objective()!=null)for(int i=0;i<size;i++){
            var ordered=solved.assignments().get(i*2).quantity().multiply(r.multiple());
            var arrival=i>=r.leadPeriods()?solved.assignments().get((i-r.leadPeriods())*2).quantity().multiply(r.multiple()):ZERO;
            var end=solved.assignments().get(size*2+i).quantity();
            schedule.add(new Schedule(r.periods().get(i).label(),ordered,arrival,r.periods().get(i).authorizedIncoming(),demand.get(i),end));
            purchase=purchase.add(ordered.multiply(r.unitCost()));ordering=ordering.add(solved.assignments().get(i*2+1).quantity().multiply(r.orderingCost()));
            holding=holding.add(end.multiply(r.holdingPerPeriod()));
        }
        return new PeriodResult(solved,schedule,solved.objective()==null?null:purchase,solved.objective()==null?null:ordering,
                solved.objective()==null?null:holding,solved.objective()==null?null:purchase.add(ordering),List.of(
                "Opening available excludes reservations, held and in-transit stock. Scheduled existing receipts must be entered only from authorized remaining receiving authority.",
                r.demandIncludesCommitments()?"Period demand consumes overlapping confirmed unreserved commitments using the maximum of the two.":"Entered demand excludes confirmed unreserved commitments; the two are added.",
                "Hard demand satisfaction and end-period inventory conservation. Lead time shifts arrivals by whole periods. Storage capacity applies to closing inventory; intraperiod peaks are not modeled.",
                "Budget includes placed orders and fixed charges. Holding cost applies to ending inventory; orders unable to arrive within the horizon are excluded."));
    }

    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public RebalanceResult rebalance(RebalanceRequest r){
        require(r!=null,"Enter rebalancing assumptions.");label(r.unit(),"Unit");
        rows(r.sites(),2,12,"sites");rows(r.lanes(),1,24,"lanes");
        var sites=new LinkedHashMap<String,Site>();var surplus=new LinkedHashMap<String,BigDecimal>();var shortages=new LinkedHashMap<String,BigDecimal>();
        for(var site:r.sites()){
            label(site.name(),"Site");require(sites.putIfAbsent(site.name(),site)==null,"Sites must be distinct.");
            nonnegative(site.available(),"Current available",false);nonnegative(site.demand(),"Planning demand",false);
            nonnegative(site.authorizedIncoming(),"Authorized incoming",false);nonnegative(site.buffer(),"Required buffer",false);
            var projected=site.available().add(site.authorizedIncoming()).subtract(site.demand()).subtract(site.buffer());
            surplus.put(site.name(),site.available().subtract(site.demand()).subtract(site.buffer()).max(ZERO));
            shortages.put(site.name(),projected.negate().max(ZERO));
        }
        var builder=new Model();var unique=new HashSet<String>();
        for(int i=0;i<r.lanes().size();i++){
            var lane=r.lanes().get(i);
            require(sites.containsKey(lane.source())&&sites.containsKey(lane.destination())&&!lane.source().equals(lane.destination())
                    &&unique.add(lane.source()+"\n"+lane.destination()),"Choose distinct eligible source/destination pairs.");
            nonnegative(lane.cost(),"Explicit transfer unit cost",false);nonnegative(lane.capacity(),"Transfer capacity",false);
            var max=lane.capacity().min(surplus.get(lane.source())).min(shortages.get(lane.destination()));
            if(r.integer())max=max.setScale(0,RoundingMode.FLOOR);
            builder.variable("Lane "+(i+1),ONE,ZERO,max,r.integer());
        }
        for(var site:sites.keySet()){
            var outgoing=new LinkedHashMap<Integer,BigDecimal>();var incoming=new LinkedHashMap<Integer,BigDecimal>();
            for(int i=0;i<r.lanes().size();i++){
                var lane=r.lanes().get(i);if(lane.source().equals(site))outgoing.put(i,ONE);
                if(lane.destination().equals(site))incoming.put(i,ONE);
            }
            if(!outgoing.isEmpty())builder.row("Source "+site,outgoing,null,surplus.get(site));
            if(!incoming.isEmpty())builder.row("Destination "+site,incoming,null,shortages.get(site));
        }
        var first=solve(builder,Goal.MAXIMIZE,null);
        var notes=List.of("First maximize covered shortage; then minimize explicit transfer cost at the verified coverage level.",
                "Transfers move free currently available stock only. Source buffers and planning requirements are protected. Incoming authority informs projected balances but cannot be transferred.",
                "Only net-surplus to net-deficit paths are permitted. Remaining shortage is explicitly allowed; no assumed avoided procurement cost.");
        var baselineShortage=shortages.values().stream().reduce(ZERO,BigDecimal::add);
        if(first.objective()==null)return new RebalanceResult(first,List.of(),List.of(),null,null,baselineShortage,notes);
        builder.row("Verified coverage",builder.objective(),first.objective().setScale(6,RoundingMode.HALF_UP),first.objective().setScale(6,RoundingMode.HALF_UP));
        for(int i=0;i<r.lanes().size();i++){
            var variable=builder.variables.get(i);builder.variables.set(i,new Variable(variable.name(),r.lanes().get(i).cost(),variable.lower(),variable.upper(),variable.integer()));
        }
        var second=solve(builder,Goal.MINIMIZE,null);
        if(second.objective()==null)return new RebalanceResult(second,List.of(),List.of(),null,null,baselineShortage,notes);
        if(first.status()!=Status.OPTIMAL&&second.status()==Status.OPTIMAL)second=new Result(Status.FEASIBLE,"Cost verified at feasible coverage; maximum coverage unproven.",
                second.objective(),second.assignments(),second.constraints(),second.comparison(),second.assumptions(),second.warnings());
        var transfers=new ArrayList<Transfer>();
        var projected=new LinkedHashMap<String,BigDecimal>();
        for(var site:sites.values())projected.put(site.name(),site.available().add(site.authorizedIncoming()).subtract(site.demand()));
        BigDecimal covered=ZERO;
        for(int i=0;i<r.lanes().size();i++){
            var lane=r.lanes().get(i);var quantity=second.assignments().get(i).quantity();
            if(quantity.signum()==0)continue;
            transfers.add(new Transfer(lane.source(),lane.destination(),quantity,quantity.multiply(lane.cost())));
            projected.compute(lane.source(),(k,v)->v.subtract(quantity));projected.compute(lane.destination(),(k,v)->v.add(quantity));
            covered=covered.add(quantity);
        }
        var balances=sites.values().stream().map(site->new SiteBalance(site.name(),projected.get(site.name()),
                site.buffer().subtract(projected.get(site.name())).max(ZERO))).toList();
        return new RebalanceResult(second,transfers,balances,covered,balances.stream().map(SiteBalance::remainingShortage).reduce(ZERO,BigDecimal::add),baselineShortage,notes);
    }

    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public RebalanceResult rebalanceErp(ErpRebalanceRequest request){
        require(request!=null&&request.productId()!=null,"Choose an active product.");
        rows(request.sites(),2,12,"warehouses");
        var evidence=context(request.productId());
        var unique=new HashSet<UUID>();
        var sites=new ArrayList<Site>();
        for(var entered:request.sites()){
            require(entered.warehouseId()!=null&&unique.add(entered.warehouseId()),"Select distinct stock locations.");
            var stock=evidence.stock().stream().filter(row->row.id().equals(entered.warehouseId())&&row.available()!=null).findFirst()
                    .orElseThrow(()->new IllegalArgumentException("An authorized operational warehouse with known stock is required."));
            nonnegative(entered.demand(),"Demand target",false);nonnegative(entered.incoming(),"Modeled incoming",false);
            require(entered.incoming().compareTo(stock.authorizedIncoming())<=0,"Modeled receipts exceed current approved receiving authority.");
            nonnegative(entered.buffer(),"Warehouse buffer",false);
            sites.add(new Site(stock.name(),stock.available(),entered.demand().max(stock.confirmedUnreserved()),entered.incoming(),entered.buffer()));
        }
        var result=rebalance(new RebalanceRequest(evidence.unit(),evidence.integer(),sites,request.lanes()));
        var notes=new ArrayList<>(result.assumptions());
        notes.add("ERP available stock, unreserved confirmed commitments and authorized receiving limits revalidated at "+evidence.generatedAt()+". The demand target is bounded below by confirmed unreserved commitments.");
        return new RebalanceResult(result.solver(),result.transfers(),result.balances(),result.coveredShortage(),result.remainingShortage(),result.baselineShortage(),notes);
    }

    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    @Transactional(readOnly=true)
    public Context context(UUID product){
        var base=jdbc.query("""
                SELECT p.sku,p.name,u.code,NOT u.allows_decimal AS whole FROM products p JOIN units u ON u.id=p.unit_id
                WHERE p.id=? AND p.status='ACTIVE'
                """,(row,index)->new Context(product,row.getString("sku"),row.getString("name"),row.getString("code"),row.getBoolean("whole"),
                List.of(),List.of(),Instant.now()),product).stream().findFirst().orElseThrow(()->new IllegalArgumentException("Choose an active product."));
        var suppliers=jdbc.query("""
                SELECT DISTINCT ON (s.id) s.id,s.name,i.unit_cost,p.po_number,p.order_date
                FROM purchase_order_items i JOIN purchase_orders p ON p.id=i.purchase_order_id JOIN suppliers s ON s.id=p.supplier_id
                WHERE i.product_id=? AND s.active AND p.status IN ('APPROVED','PARTIALLY_RECEIVED','RECEIVED','CLOSED')
                ORDER BY s.id,p.order_date DESC,p.id LIMIT 20
                """,(row,index)->new SupplierEvidence(row.getObject("id",UUID.class),row.getString("name"),row.getBigDecimal("unit_cost"),
                "Recorded order "+row.getString("po_number")+" · "+row.getDate("order_date")),product);
        var stock=jdbc.query("""
                SELECT h.warehouse_id,left(concat(w.code,' · ',h.warehouse_name),80) AS warehouse_name,h.quantity,h.reserved_qty,h.available,
                  coalesce(d.unreserved,0) AS unreserved,coalesce(r.authorized,0) AS authorized
                FROM inventory_stock_health h JOIN warehouses w ON w.id=h.warehouse_id
                LEFT JOIN LATERAL (
                  SELECT sum(greatest(i.quantity-i.fulfilled_qty-i.reserved_qty,0)) AS unreserved
                  FROM sales_order_items i JOIN sales_orders o ON o.id=i.sales_order_id
                  WHERE i.product_id=h.product_id AND o.warehouse_id=h.warehouse_id AND o.status IN ('CONFIRMED','PARTIALLY_FULFILLED')
                ) d ON true
                LEFT JOIN LATERAL (
                  SELECT sum(greatest(b.remaining,0)) AS authorized
                  FROM receiving_allocation_balances b JOIN receiving_plans plan ON plan.id=b.plan_id
                  JOIN purchase_orders po ON po.id=plan.purchase_order_id JOIN purchase_order_items i ON i.id=b.order_item_id
                  WHERE b.warehouse_id=h.warehouse_id AND i.product_id=h.product_id AND plan.state='ACTIVE'
                    AND po.status IN ('APPROVED','PARTIALLY_RECEIVED')
                ) r ON true
                WHERE h.product_id=? AND w.operational_active ORDER BY h.warehouse_name LIMIT 12
                """,(row,index)->new StockEvidence(row.getObject("warehouse_id",UUID.class),row.getString("warehouse_name"),
                row.getBigDecimal("quantity"),row.getBigDecimal("reserved_qty"),row.getBigDecimal("available"),
                row.getBigDecimal("unreserved"),row.getBigDecimal("authorized")),product);
        return new Context(product,base.sku(),base.name(),base.unit(),base.integer(),suppliers,stock,base.generatedAt());
    }

    private Result solve(Model builder,Goal goal,Map<String,BigDecimal> baseline){
        return optimizer.solve(new Scenario(Type.LINEAR,"scenario quantities","EGP",
                new LinearProblem(goal,List.copyOf(builder.variables),builder.constraints()),null,null,baseline));
    }
    private static void optional(BigDecimal value,String label){if(value!=null)nonnegative(value,label,false);}
    private static Map<String,BigDecimal> lotBaseline(Model model,List<BigDecimal> quantities,List<BigDecimal> multiples){
        require(quantities.size()==multiples.size(),"Baseline needs one quantity for each offer or period.");
        Map<String,BigDecimal> values=new LinkedHashMap<>();
        for(int i=0;i<quantities.size();i++){
            var quantity=quantities.get(i);nonnegative(quantity,"Baseline quantity",false);
            require(quantity.remainder(multiples.get(i)).signum()==0,"Baseline must respect order multiples.");
            values.put(model.variables.get(i*2).name(),quantity.divide(multiples.get(i)));
            values.put(model.variables.get(i*2+1).name(),quantity.signum()==0?ZERO:ONE);
        }
        return values;
    }
    private static final class Model {
        private record Row(String name,Map<Integer,BigDecimal> coefficients,BigDecimal lower,BigDecimal upper){}
        final List<Variable> variables=new ArrayList<>();final List<Row> rows=new ArrayList<>();
        void variable(String name,BigDecimal cost,BigDecimal lower,BigDecimal upper,boolean integer){
            variables.add(new Variable(name,cost,lower,upper,integer));
        }
        void row(String name,Map<Integer,BigDecimal> values,BigDecimal lower,BigDecimal upper){
            rows.add(new Row(name,Map.copyOf(values),lower,upper));
        }
        void lot(String name,BigDecimal multiple,BigDecimal minimum,BigDecimal max,BigDecimal unit,BigDecimal fixed){
            var index=variables.size();
            var upper=max.divide(multiple,0,RoundingMode.FLOOR);
            var lower=minimum.divide(multiple,0,RoundingMode.CEILING).max(ONE);
            variable(name+" lots",unit.multiply(multiple),ZERO,upper,true);
            variable(name+" selected",fixed,ZERO,upper.compareTo(lower)>=0?ONE:ZERO,true);
            row(name+" upper",Map.of(index,ONE,index+1,upper.negate()),null,ZERO);
            row(name+" minimum",Map.of(index,ONE,index+1,lower.negate()),ZERO,null);
        }
        Map<Integer,BigDecimal> objective(){
            var result=new LinkedHashMap<Integer,BigDecimal>();
            for(int i=0;i<variables.size();i++)result.put(i,variables.get(i).objective());return result;
        }
        List<Constraint> constraints(){return rows.stream().map(row->new Constraint(row.name(),
                java.util.stream.IntStream.range(0,variables.size()).mapToObj(i->row.coefficients().getOrDefault(i,ZERO)).toList(),
                row.lower(),row.upper())).toList();}
    }
}
