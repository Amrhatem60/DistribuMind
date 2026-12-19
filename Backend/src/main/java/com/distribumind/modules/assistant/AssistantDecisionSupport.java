package com.distribumind.modules.assistant;

import com.distribumind.modules.assistant.AssistantAnalysis.*;
import com.distribumind.modules.assistant.AssistantQueries.Context;
import com.distribumind.modules.assistant.AssistantService.Metric;
import com.distribumind.modules.optimization.OptimizationService;
import com.distribumind.modules.optimization.EmbeddedOptimizationService;
import com.distribumind.modules.optimization.AdvancedProcurementService;
import com.distribumind.modules.optimization.ProcurementForecast;
import static com.distribumind.modules.optimization.AdvancedProcurementModels.*;
import com.distribumind.modules.planning.application.service.ForecastService;
import com.distribumind.modules.planning.presentation.dto.ForecastDtos;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import static com.distribumind.modules.optimization.OptimizationModel.*;

@Component
class AssistantDecisionSupport {
    private static final String FORECAST_PATH = "/demand-planning";
    private static final Pattern DAYS = Pattern.compile("(?:next\\s+|خلال\\s+)(\\d{1,3})\\s*(?:days?|يوم|أيام)");
    private static final int SCAN_LIMIT = 3;
    private final ForecastService forecasts;
    private final OptimizationService optimization;
    private final ObjectMapper json;
    private final EmbeddedOptimizationService embedded;
    private final AdvancedProcurementService procurement;
    private final ProcurementForecast procurementForecast;
    private final com.distribumind.modules.optimization.ResourcePlanningService resourcePlanning;
    private final com.distribumind.modules.optimization.RiskPlanningService riskPlanning;
    private final Semaphore scans = new Semaphore(1);

    AssistantDecisionSupport(ForecastService forecasts, OptimizationService optimization, ObjectMapper json,
                             EmbeddedOptimizationService embedded,AdvancedProcurementService procurement,ProcurementForecast procurementForecast,com.distribumind.modules.optimization.ResourcePlanningService resourcePlanning,com.distribumind.modules.optimization.RiskPlanningService riskPlanning) {
        this.forecasts = forecasts;
        this.optimization = optimization;
        this.json = json;
        this.embedded = embedded;
        this.procurement=procurement;
        this.procurementForecast=procurementForecast;this.resourcePlanning=resourcePlanning;this.riskPlanning=riskPlanning;
    }

    Context forecast(AssistantQuestion q, UUID product, UUID warehouse, boolean scan) {
        var latest = LocalDate.now(ZoneId.of("Africa/Cairo")).minusDays(1);
        boolean explicit = Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b").matcher(q.text()).find();
        boolean lastMonth = AssistantQuestion.has(q.text(), "last month", "الشهر الماضي", "الشهر اللي فات");
        var start = explicit || lastMonth ? q.from() : latest.minusDays(89);
        var end = explicit || lastMonth ? q.to() : latest;
        var day = DAYS.matcher(q.text());
        int horizon = day.find() ? Integer.parseInt(day.group(1))
                : AssistantQuestion.has(q.text(), "next week", "الأسبوع الجاي") ? 7 : 30;
        var frequency = AssistantQuestion.has(q.text(), "weekly", "أسبوعي") ? ForecastDtos.Frequency.WEEKLY : ForecastDtos.Frequency.DAILY;
        var lead = number(q.text(), "lead", 90);
        var level = number(q.text(), "service", 99);
        BigDecimal order = decimal(q.text(), "ordering");
        BigDecimal holding = decimal(q.text(), "holding");
        if (AssistantQuestion.has(q.text(),"optimal purchase quantity","best order quantity","كمية الشراء المثلى","أفضل كمية للشراء")
                && (order==null||holding==null||warehouse==null)) {
            return AssistantQueries.empty(q,"Choose product:SKU warehouse:CODE ordering:EGP holding:EGP-per-unit-year to evaluate the optimal purchase quantity.");
        }
        if (level != null && level < 50 || (order == null) != (holding == null)) {
            throw new IllegalArgumentException("Enter a service level from 50 to 99 and enter both EOQ costs together.");
        }
        if (scan) {
            if (product != null) throw new IllegalArgumentException("A shortage scan takes one warehouse and no product filter.");
            return scan(q, warehouse, start, end, frequency, horizon);
        }
        if (product == null) return AssistantQueries.empty(q, "Which product should I forecast? Enter its name or product:SKU. Add warehouse:CODE to select one site.");
        ForecastDtos.Response answer;
        try {
            answer = forecasts.forecast(new ForecastDtos.Request(product, warehouse, start, end, frequency, horizon,
                    lead, level == null ? null : BigDecimal.valueOf(level), order, holding));
        } catch (ResponseStatusException failure) {
            if (failure.getStatusCode().value() != 503) throw failure;
            return new Context(start, end, List.of(), "Demand Forecasting V2", "", "Forecasting is temporarily unavailable.",
                    new AssistantAnalysis("FORECAST", "SERVICE_UNAVAILABLE", FORECAST_PATH,
                            List.of("Current stock and other ERP reports remain available."), List.of(), List.of()), null);
        }
        var result = answer.result();
        var metrics = new ArrayList<Metric>();
        String unit = answer.product().unit();
        metric(metrics, "Expected recorded issues", result.path("total"), unit);
        metric(metrics, "Available stock", answer.inventory().available(), unit);
        var plan = result.path("inventoryPlan");
        metric(metrics, "Estimated coverage", plan.path("stockCoverageDays"), "days");
        metric(metrics, "Coverage at least", plan.path("coverageAtLeastDays"), "days");
        metric(metrics, "Projected shortage", plan.path("shortage"), unit);
        metric(metrics, "Replenishment estimate", plan.path("replenishment"), unit);
        metric(metrics, "Expected stock remaining", plan.path("remainingAfterHorizon"), unit);
        metric(metrics, "Lead-time demand", plan.path("leadTimeDemand"), unit);
        metric(metrics, "Safety stock", plan.path("safetyStock"), unit);
        metric(metrics, "Reorder point", plan.path("reorderPoint"), unit);
        metric(metrics, "Confirmed outstanding demand", answer.commitments().openDemand(), unit);
        metric(metrics, "Authorized incoming supply", answer.commitments().authorizedIncoming(), unit);
        metric(metrics, "EOQ", answer.eoq() == null ? null : answer.eoq().orderQuantity(), unit);
        var notes = new ArrayList<String>();
        notes.add(result.path("reason").asText());
        for (JsonNode reason : result.path("confidenceReasons")) notes.add(reason.asText());
        if (plan.path("safetyStock").isNull()) notes.add("Safety stock requires eligible observed daily history and lead-time and service-level assumptions.");
        notes.add(result.path("intervals").asText());
        var rows = new ArrayList<Row>();
        rows.add(new Row("Model", value(result.path("selectedModel")), frequency.name()));
        rows.add(new Row("History selected", start + " to " + end, "Cairo calendar"));
        var future = result.path("forecast");
        if (!future.isEmpty()) rows.add(new Row("Forecast period", future.get(0).path("date").asText() + " to "
                + future.get(future.size() - 1).path("through").asText(), horizon + " days"));
        rows.add(new Row("History quality", answer.quality().observedDays() + " observed / " + answer.quality().missingDays() + " missing",
                answer.quality().depletionDays() + " depleted / " + answer.quality().depletionUnknownDays() + " unverified"));
        for (var model : result.path("models")) if (model.path("name").asText().equals(result.path("selectedModel").asText())) {
            rows.add(new Row("Selected backtest MAE", value(model.path("mae")), "WAPE " + value(model.path("wape"))));
        }
        if (result.path("holdout").isObject()) {
            rows.add(new Row("Independent holdout MAE", value(result.path("holdout").path("mae")),
                    "Horizon WAPE " + value(result.path("holdout").path("horizonWape"))));
        }
        var series = new ArrayList<Point>();
        var history = result.path("history");
        for (int i = Math.max(0, history.size() - 90); i < history.size(); i++) {
            var p = history.get(i);
            series.add(new Point(p.path("date").asText(), quantity(p.path("quantity")), null));
        }
        for (var p : future) series.add(new Point(p.path("date").asText(), null, quantity(p.path("quantity"))));
        return new Context(start, end, metrics, "Demand Forecasting V2 · " + answer.target(),
                answer.product().name() + " · " + (answer.warehouses().isEmpty() ? "No stocked sites" :
                        answer.warehouses().stream().map(ForecastDtos.Warehouse::name).limit(8).reduce((a,b) -> a + ", " + b).orElse("")),
                "Recorded outbound fulfilment is a demand proxy. Open commitments and approved incoming supply are separate. Results are advisory.",
                new AssistantAnalysis("FORECAST", result.path("confidence").asText(), FORECAST_PATH, notes, series, rows), q.text());
    }

    private Context scan(AssistantQuestion q, UUID warehouse, LocalDate start, LocalDate end,
                         ForecastDtos.Frequency frequency, int horizon) {
        if (warehouse == null) return AssistantQueries.empty(q, "Choose one warehouse with warehouse:CODE for a bounded shortage scan.");
        if (!scans.tryAcquire()) return AssistantQueries.empty(q, "Another shortage scan is running. Try again shortly.");
        try {
            var products = forecasts.options().products();
            var rows = new ArrayList<Row>();
            int unavailable = 0;
            int limited = 0;
            int attempted = 0;
            long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
            for (var product : products.stream().limit(SCAN_LIMIT).toList()) {
                if (System.nanoTime() > deadline) break;
                attempted++;
                try {
                    var outcome = forecasts.forecast(new ForecastDtos.Request(product.id(), warehouse, start, end, frequency,
                            horizon, null, null, null, null));
                    var result = outcome.result();
                    String confidence = result.path("confidence").asText();
                    var shortage = quantity(result.path("inventoryPlan").path("shortage"));
                    if (shortage == null) unavailable++;
                    else if ("LIMITED".equals(confidence)) limited++;
                    if (shortage == null || shortage.signum() > 0 || "LIMITED".equals(confidence)) {
                        rows.add(new Row(product.sku() + " · " + product.name(),
                                shortage == null ? "Unavailable" : shortage.toPlainString() + " " + product.unit(), confidence));
                    }
                } catch (ResponseStatusException failure) {
                    if (failure.getStatusCode().value() != 503) throw failure;
                    unavailable++;
                    break;
                }
            }
            return new Context(start, end, List.of(new Metric("Products attempted", attempted, "count"),
                    new Metric("Skipped active products", products.size() - attempted, "count"),
                    new Metric("Unavailable forecasts", unavailable, "count"), new Metric("Limited-confidence forecasts", limited, "count")),
                    "Demand Forecasting V2", q.filters().get("warehouse"), "First three active catalog products at most. Scope is partial, and limited estimates require review.",
                    new AssistantAnalysis("FORECAST", "PARTIAL SCAN", FORECAST_PATH, List.of(), List.of(), rows), null);
        } finally {
            scans.release();
        }
    }

    Context optimization(AssistantQuestion q) {
        var text = q.text();
        Scenario input;
        boolean explicit = text.regionMatches(true, 0, "solve or {", 0, 10);
        if (explicit) {
            try {
                input = json.readerFor(Scenario.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                        DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readValue(text.substring(9));
            } catch (java.io.IOException badInput) {
                return AssistantQueries.empty(q, "Use solve or followed by a compact JSON body matching the existing OR Solve request.");
            }
        } else {
            Type type = AssistantQuestion.has(text,"warehouse allocation","تخصيص المخازن") ? Type.WAREHOUSE
                    : AssistantQuestion.has(text,"resource allocation","allocate available resources","تخصيص الموارد","توزيع الموارد المتاحة") ? Type.RESOURCE
                    : AssistantQuestion.has(text,"linear programming","product mix","البرمجة الخطية","مزيج المنتجات") ? Type.LINEAR
                    : AssistantQuestion.has(text,"eoq","حجم الطلب الاقتصادي") ? Type.EOQ : Type.TRANSPORTATION;
            if (!AssistantQuestion.has(text, "demo", "example", "reference", "مثال", "تجريبي")) {
                if (AssistantQuestion.has(text,"explain", "objective", "constraint", "formulation", "اشرح", "الهدف", "القيود")) {
                    return new Context(q.from(),q.to(),List.of(),"Decision Intelligence · "+type,"Model explanation",
                            "Request the demo or send an explicit OR scenario to calculate a solution.",
                            new AssistantAnalysis("OPTIMIZATION","MODEL FORMULATION","/operations-research",
                                    List.of(formula(type, null)),List.of(),List.of()),null);
                }
                return AssistantQueries.empty(q, type==Type.LINEAR
                        ? "For a contribution mix, supply each product's unit contribution, resource consumption, capacity and allowed quantities in Advanced Optimization."
                        : type==Type.RESOURCE ? "Supply each resource's capacity, requirement and assignment costs in Advanced Optimization."
                        : "Select a Decision Intelligence model and request its demo, or send solve or followed by the typed scenario JSON.");
            }
            input = demo(type);
        }
        if (input == null || input.type() == null) return AssistantQueries.empty(q, "Choose a supported OR model.");
        var outcome = optimization.solve(input);
        var metrics = new ArrayList<Metric>();
        if (outcome.objective() != null) metric(metrics, input.type() == Type.TRANSPORTATION ? "Optimal transportation cost" : "Verified objective",
                outcome.objective(), input.objectiveUnit());
        if (outcome.comparison() != null) {
            metric(metrics, "Feasible baseline cost", outcome.comparison().baselineObjective(), input.objectiveUnit());
            metric(metrics, "Verified savings", outcome.comparison().improvement(), input.objectiveUnit());
        }
        var rows = new ArrayList<Row>();
        outcome.assignments().stream().limit(12).forEach(a -> rows.add(new Row(a.name(), String.valueOf(a.quantity()), input.quantityUnit())));
        outcome.constraints().stream().limit(12).forEach(c -> rows.add(new Row(c.name(), String.valueOf(c.activity()),
                "Lower " + show(c.lower()) + " · Upper " + show(c.upper()) + " · Slack " + show(c.slack()))));
        var notes = new ArrayList<>(List.of(formula(input.type(), input.linear()), outcome.message()));
        notes.addAll(outcome.warnings());
        return new Context(q.from(), q.to(), metrics, "Decision Intelligence · " + input.type(),
                explicit ? "Supplied advisory scenario" : "Synthetic demo", "Advisory solver output.",
                new AssistantAnalysis("OPTIMIZATION", outcome.status().name(), "/operations-research", notes, List.of(), rows), q.text());
    }

    Context distribution(AssistantQuestion q, UUID product) {
        var amount=Pattern.compile("(?:units:|distribute\\s+|توزيع\\s+)([0-9]{1,9}(?:\\.[0-9]{1,3})?)").matcher(q.text());
        var costs=Pattern.compile("costs:([a-z0-9_=-]+(?:\\.[0-9]+)?(?:,[a-z0-9_=-]+(?:\\.[0-9]+)?)*)").matcher(q.text());
        if(product==null||!amount.find()||!costs.find()) {
            return AssistantQueries.empty(q,"Specify product:SKU units:500 costs:CAI=5,GZA=7. Only the named warehouses with observed available stock are considered; rates are your explicit assumptions.");
        }
        var rates=new java.util.LinkedHashMap<String,BigDecimal>();
        for(var token:costs.group(1).split(",")) {
            var pair=token.split("=",-1);
            if(pair.length!=2||rates.containsKey(pair[0])) throw new IllegalArgumentException("Enter distinct warehouse codes and numeric per-unit costs.");
            try { rates.put(pair[0],new BigDecimal(pair[1])); }
            catch(NumberFormatException bad) { throw new IllegalArgumentException("Enter numeric per-unit costs."); }
        }
        var evaluation=embedded.distribute(product,new BigDecimal(amount.group(1)),rates);
        var answer=evaluation.result();
        var metrics=new ArrayList<Metric>();
        metric(metrics,"Optimal transportation cost",answer.objective(),"EGP");
        var rows=answer.assignments().stream().map(row->new Row(row.name(),show(row.quantity()),evaluation.scenario().quantityUnit())).toList();
        return new Context(q.from(),q.to(),metrics,"Decision Intelligence · scoped stock allocation","Current available stock",
                "Only entered rates and named warehouses are used. Advisory allocation; no transfers or dispatches are created.",
                new AssistantAnalysis("OPTIMIZATION",answer.status().name(),"/operations-research",
                        List.of(answer.message(),"Current stock is an availability snapshot. Confirm route eligibility and capacity before execution."),List.of(),rows),q.text());
    }

    Context procurement(AssistantQuestion q,UUID product) {
        var text=q.text();
        if(text.toLowerCase(java.util.Locale.ROOT).startsWith("solve risk "))return risk(q);
        if(AssistantQuestion.riskIntent(text))return riskAssumptions(q,product);
        if(text.toLowerCase(java.util.Locale.ROOT).startsWith("solve resource "))return resources(q);
        if(AssistantQuestion.resourceIntent(text))return resourceAssumptions(q,product);
        var metrics=new ArrayList<Metric>();var rows=new ArrayList<Row>();var notes=new ArrayList<String>();
        String status;
        if(text.toLowerCase(java.util.Locale.ROOT).startsWith("solve procurement ")){
            int start=text.indexOf('{');
            if(start<0)return AssistantQueries.empty(q,"Use solve procurement eoq/supplier/periods/rebalance/forecast-eoq followed by its typed JSON request.");
            var model=text.substring("solve procurement ".length(),start).strip().toLowerCase(java.util.Locale.ROOT);
            try{
                switch(model){
                    case "eoq","forecast-eoq" -> {
                        EoqResult result;
                        if(model.equals("forecast-eoq")){
                            var f=procurementForecast.evaluate(read(text.substring(start),ForecastEoqRequest.class));
                            if(f.optimization()==null)return AssistantQueries.empty(q,"The forecast is unavailable or limited; use explicit planning assumptions.");
                            result=f.optimization();notes.add("Evaluated forecast "+f.forecast().result().path("selectedModel").asText()+" · "+f.forecast().target());
                        }else result=procurement.eoq(read(text.substring(start),EoqRequest.class));
                        status=result.status().name();notes.add(result.message());notes.addAll(result.assumptions());
                        if(result.recommended()!=null){
                            metric(metrics,"Recommended order quantity",result.recommended().quantity(),"units");
                            metric(metrics,"Annual comparable cost",result.recommended().totalAnnual(),"EGP");
                            metric(metrics,"Annual ordering cost",result.recommended().orderingAnnual(),"EGP");
                            metric(metrics,"Annual holding cost",result.recommended().holdingAnnual(),"EGP");
                        }
                    }
                    case "supplier" -> {
                        var result=procurement.purchase(read(text.substring(start),PurchaseRequest.class));
                        status=result.solver().status().name(); notes.add(result.solver().message());notes.addAll(result.assumptions());
                        metric(metrics,"Modeled procurement cost",result.solver().objective(),"EGP");
                        for(var line:result.orders())rows.add(new Row(line.supplier()+" · "+line.product(),show(line.quantity())+" "+line.unit(),show(line.purchase())+" EGP purchase"));
                        constraints(rows,result.solver());
                    }
                    case "periods","forecast-periods" -> {
                        PeriodResult result;
                        if(model.equals("forecast-periods")){
                            var f=procurementForecast.periods(read(text.substring(start),ForecastPeriodsRequest.class));
                            if(f.optimization()==null)return AssistantQueries.empty(q,"The selected forecast does not qualify for an inventory plan.");
                            result=f.optimization();
                        }else result=procurement.periods(read(text.substring(start),PeriodRequest.class));
                        status=result.solver().status().name();notes.add(result.solver().message());notes.addAll(result.assumptions());
                        metric(metrics,"Modeled inventory cost",result.solver().objective(),"EGP");
                        for(var line:result.schedule())rows.add(new Row(line.period(),show(line.order()),"End stock "+show(line.endingInventory())));
                        constraints(rows,result.solver());
                    }
                    case "rebalance" -> {
                        var result=procurement.rebalance(read(text.substring(start),RebalanceRequest.class));
                        status=result.solver().status().name();notes.add(result.solver().message());notes.addAll(result.assumptions());
                        metric(metrics,"Modeled transfer cost",result.solver().objective(),"EGP");
                        metric(metrics,"Remaining shortage",result.remainingShortage(),"units");
                        for(var line:result.transfers())rows.add(new Row(line.source()+" to "+line.destination(),show(line.quantity()),show(line.cost())+" EGP"));
                        constraints(rows,result.solver());
                    }
                    default -> {return AssistantQueries.empty(q,"Choose eoq, supplier, periods, rebalance, forecast-eoq or forecast-periods.");}
                }
            }catch(java.io.IOException invalid){return AssistantQueries.empty(q,"Check the typed scenario field names, values and required assumptions.");}
        }else if(AssistantQuestion.has(text,"minimize total inventory cost","constrained eoq","أقل تكلفة مخزون")){
            var demand=decimal(text,"annual");var ordering=decimal(text,"ordering");var holding=decimal(text,"holding");
            var price=decimal(text,"price");var minimum=decimal(text,"minimum",true);var multiple=decimal(text,"multiple");
            if(demand==null||ordering==null||holding==null||price==null||minimum==null||multiple==null)
                return AssistantQueries.empty(q,"Enter annual:10000 ordering:100 holding:2 price:5 minimum:0 multiple:1 and optional maximum, storage and budget. Use explicit assumptions or the forecast-linked planning workspace.");
            var result=procurement.eoq(new EoqRequest(demand,ordering,holding,minimum,multiple,decimal(text,"maximum"),
                    decimal(text,"storage"),decimal(text,"budget"),null,null,null,Discount.ALL_UNITS,List.of(new Tier(BigDecimal.ZERO,price))));
            status=result.status().name();notes.add(result.message());notes.addAll(result.assumptions());
            if(result.recommended()!=null){metric(metrics,"Recommended order quantity",result.recommended().quantity(),"units");metric(metrics,"Annual comparable cost",result.recommended().totalAnnual(),"EGP");}
        }else{
            if(product!=null){
                var evidence=procurement.context(product);
                evidence.suppliers().stream().limit(6).forEach(s->rows.add(new Row(s.name(),show(s.recordedUnitCost())+" EGP",s.source())));
                evidence.stock().stream().limit(6).forEach(s->rows.add(new Row(s.name(),show(s.available())+" "+evidence.unit(),"Current availability")));
            }
            return new Context(q.from(),q.to(),List.of(),"Advanced procurement · explicit assumptions","Planning inputs",
                    "Specify demand, eligibility, rates, capacity, multiples, budget and any timing constraints. Use the corresponding typed scenario in Decision Intelligence.",
                    new AssistantAnalysis("OPTIMIZATION","ASSUMPTIONS_REQUIRED","/operations-research",
                            List.of("Recorded prices are historical evidence. Supply current terms and required constraints."),List.of(),rows),null);
        }
        return new Context(q.from(),q.to(),metrics,"Advanced procurement · verified calculation","Advisory scenario",
                "Amounts are hypothetical modeled costs. No purchasing or inventory transactions were created.",
                new AssistantAnalysis("OPTIMIZATION",status,"/operations-research",notes,List.of(),rows.stream().limit(24).toList()),q.text());
    }

    private Context riskAssumptions(AssistantQuestion q,UUID product){
        var rows=new ArrayList<Row>();
        if(product!=null){var evidence=procurement.context(product);evidence.stock().stream().limit(6).forEach(site->rows.add(new Row(site.name(),show(site.available())+" "+evidence.unit(),"Current available stock")));}
        String missing=q.language().equals("ar")?"\u062d\u062f\u062f \u0627\u0644\u0645\u0646\u062a\u062c \u0648\u0627\u0644\u0645\u062e\u0632\u0646 \u0648\u0627\u0644\u0637\u0644\u0628 \u0648\u0627\u0644\u062a\u0643\u0627\u0644\u064a\u0641 \u0648\u0627\u0641\u062a\u0631\u0627\u0636\u0627\u062a \u0627\u0644\u0627\u062d\u062a\u0645\u0627\u0644.":"Enter the product/site, fixed purchase plan, demand alternatives, supplier terms, budget and capacity. Probabilities are optional for stress testing and required for simulation or expected-cost planning.";
        return new Context(q.from(),q.to(),List.of(),"Risk planning - authorized assumptions","Advisory scenario",missing,new AssistantAnalysis("OPTIMIZATION","ASSUMPTIONS_REQUIRED","/operations-research?risk=stress",List.of(missing,"Forecast confidence is not an event probability."),List.of(),rows),null);
    }
    private Context risk(AssistantQuestion q){
        var text=q.text();int start=text.indexOf('{');if(start<0)return AssistantQueries.empty(q,"Enter solve risk stress/simulate/robust/stochastic and a typed JSON scenario.");
        var mode=text.substring("solve risk ".length(),start).strip().toLowerCase(java.util.Locale.ROOT);
        var metrics=new ArrayList<Metric>();var rows=new ArrayList<Row>();var notes=new ArrayList<String>();String status="VERIFIED";
        try{
            com.distribumind.modules.optimization.RiskPlanningModels.StressResult stress=null;
            if(mode.equals("stress"))stress=riskPlanning.stress(read(text.substring(start),com.distribumind.modules.optimization.RiskPlanningModels.Plan.class));
            else if(mode.equals("simulate")){
                var result=riskPlanning.simulate(read(text.substring(start),com.distribumind.modules.optimization.RiskPlanningModels.SimulationRequest.class));
                metric(metrics,"Simulated shortage probability",result.shortageProbability().multiply(BigDecimal.valueOf(100)),"percent");
                metric(metrics,"Simulated expected demand",result.demand().mean(),"units");metric(metrics,"Simulated budget excess probability",result.budgetProbability().multiply(BigDecimal.valueOf(100)),"percent");
                metric(metrics,"Seeded simulation draws",result.count(),"draws");notes.addAll(result.assumptions());
            }else if(mode.equals("robust")||mode.equals("stochastic")){
                var plan=read(text.substring(start),com.distribumind.modules.optimization.RiskPlanningModels.Plan.class);
                var result=mode.equals("robust")?riskPlanning.robust(plan):riskPlanning.stochastic(plan);status=result.solver().status().name();notes.add(result.solver().message());notes.addAll(result.assumptions());
                if(result.solver().objective()!=null)metric(metrics,"Modeled objective",result.solver().objective(),"EGP");
                result.orders().forEach((name,quantity)->rows.add(new Row(name,show(quantity)+" "+plan.unit(),"Shared first-stage order")));
                stress=result.assessment();
            }else return AssistantQueries.empty(q,"Choose stress, simulate, robust or stochastic.");
            if(stress!=null){
                if(stress.exact()!=null){metric(metrics,"Expected demand",stress.exact().expectedDemand(),"units");metric(metrics,"Expected unmet demand",stress.exact().expectedUnmet(),"units");metric(metrics,"Shortage probability",stress.exact().shortageProbability().multiply(BigDecimal.valueOf(100)),"percent");metric(metrics,"Budget excess probability",stress.exact().budgetProbability().multiply(BigDecimal.valueOf(100)),"percent");}
                metric(metrics,"Worst modeled shortage",stress.worstUnmet(),"units");metric(metrics,"Worst modeled cost",stress.worstCost(),"EGP");
                for(var outcome:stress.outcomes())rows.add(new Row(outcome.scenario(),show(outcome.unmet())+" units unmet",show(outcome.cost())+" EGP modeled spend"));
                notes.addAll(stress.assumptions());
            }
        }catch(java.io.IOException invalid){return AssistantQueries.empty(q,"Check the typed risk scenario and required assumptions.");}
        return new Context(q.from(),q.to(),metrics,"Risk planning - canonical calculation","Advisory scenario","Probability estimates are conditional on explicit scenarios. No purchasing or inventory transactions.",new AssistantAnalysis("OPTIMIZATION",status,"/operations-research?risk="+mode,notes.stream().distinct().toList(),List.of(),rows),q.text());
    }

    private Context resourceAssumptions(AssistantQuestion q,UUID product){
        String text=q.text();String mode="capacity";String missing="Enter activity limits, costs, contribution, resource usage and budget in a common basis.";
        if(AssistantQuestion.has(text,"orders should we load","\u062a\u062d\u0645\u064a\u0644 \u0627\u0644\u0637\u0644\u0628\u0627\u062a")){mode="load";missing="Choose vehicle weight and volume limits, quantities, verified dimensions, indivisibility, eligibility and benefit.";}
        else if(AssistantQuestion.has(text,"assign these eligible resources","\u062a\u062e\u0635\u064a\u0635 \u0627\u0644\u0645\u0648\u0627\u0631\u062f")){mode="assignment";missing="Enter eligible resources, simulated availability, task workload, compatibility and assignment cost.";}
        else if(AssistantQuestion.has(text,"distribute multiple products","\u062a\u0648\u0632\u064a\u0639 \u0645\u0646\u062a\u062c\u0627\u062a \u0645\u062a\u0639\u062f\u062f\u0629")){mode="transport";missing="Enter products, authorized stock, destination demand, eligible lanes, dimensions and unit freight cost.";}
        else if(AssistantQuestion.has(text,"low-cost strategy","\u0645\u0642\u0627\u0631\u0646\u0629 \u0627\u0633\u062a\u0631\u0627\u062a\u064a\u062c\u064a\u0627\u062a")){mode="strategies";missing="Enter a capacity plan and explicit coverage thresholds to compare minimum costs.";}
        List<Row> rows=new ArrayList<>();if(product!=null){var evidence=procurement.context(product);evidence.stock().stream().limit(6).forEach(site->rows.add(new Row(site.name(),show(site.available())+" "+evidence.unit(),"Current available stock")));}
        return new Context(q.from(),q.to(),List.of(),"Resource planning - authorized assumptions","Advisory scenario",missing,
                new AssistantAnalysis("OPTIMIZATION","ASSUMPTIONS_REQUIRED","/operations-research?resource="+mode,List.of(missing,"No operational booking or transaction will be created."),List.of(),rows),null);
    }

    private Context resources(AssistantQuestion q){
        var text=q.text();int start=text.indexOf('{');
        if(start<0)return AssistantQueries.empty(q,"Enter solve resource capacity/load/assignment/transport/strategies followed by the typed scenario JSON.");
        var kind=text.substring("solve resource ".length(),start).strip().toLowerCase(java.util.Locale.ROOT);
        var metrics=new ArrayList<Metric>();var rows=new ArrayList<Row>();var notes=new ArrayList<String>();
        List<com.distribumind.modules.optimization.ResourcePlanningModels.PlanResult> results;
        try{results=switch(kind){
            case "capacity"->List.of(resourcePlanning.capacity(read(text.substring(start),com.distribumind.modules.optimization.ResourcePlanningModels.CapacityPlan.class)));
            case "load"->List.of(resourcePlanning.load(read(text.substring(start),com.distribumind.modules.optimization.ResourcePlanningModels.LoadPlan.class)));
            case "assignment"->List.of(resourcePlanning.assignment(read(text.substring(start),com.distribumind.modules.optimization.ResourcePlanningModels.AssignmentPlan.class)));
            case "transport"->List.of(resourcePlanning.transport(read(text.substring(start),com.distribumind.modules.optimization.ResourcePlanningModels.TransportPlan.class)));
            case "strategies"->resourcePlanning.strategies(read(text.substring(start),com.distribumind.modules.optimization.ResourcePlanningModels.Strategies.class));
            default -> List.of();};
        }catch(java.io.IOException invalid){return AssistantQueries.empty(q,"Check the typed resource scenario and required assumptions.");}
        if(results.isEmpty())return AssistantQueries.empty(q,"Choose capacity, load, assignment, transport or strategies.");
        var first=results.get(0);int i=0;
        for(var result:results){String prefix=results.size()>1?"Alternative "+(++i)+" ":"";
            notes.add(prefix+result.solver().status()+" - "+result.solver().message());
            if(result.totalCost()!=null){metric(metrics,prefix+"Modeled cost",result.totalCost(),"EGP");metric(metrics,prefix+"Modeled contribution / benefit",result.totalContribution(),"modeled value");metric(metrics,prefix+"Coverage score",result.totalCoverage(),"scenario score");}
            for(var decision:result.decisions())rows.add(new Row(decision.name(),show(decision.quantity())+" "+decision.unit(),prefix+"Modeled cost "+show(decision.cost())));
        }
        constraints(rows,first.solver());
        return new Context(q.from(),q.to(),metrics,"Resource planning - verified calculation","Advisory scenario","Explicit assumptions; aggregate planning only. No bookings or transactions.",new AssistantAnalysis("OPTIMIZATION",first.solver().status().name(),"/operations-research?resource=capacity",notes,List.of(),rows.stream().limit(24).toList()),q.text());
    }

    private <T> T read(String body,Class<T> type)throws java.io.IOException{
        return json.readerFor(type).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readValue(body);
    }
    private static void constraints(List<Row> rows,Result result){
        result.constraints().stream().filter(row->row.slack()!=null&&row.slack().signum()==0).limit(8)
                .forEach(row->rows.add(new Row(row.name(),show(row.activity()),"Binding constraint")));
    }

    private static String formula(Type type, LinearProblem linear) {
        return switch (type) {
            case LINEAR -> (linear == null ? "Minimize or maximize" : linear.goal() == Goal.MINIMIZE ? "Minimize" : "Maximize")
                    + " the weighted sum of decision variables. Row bounds, variable bounds and whole-unit requirements define feasible solutions.";
            case EOQ -> "EOQ balances ordering and holding costs. Q = √(2DS/H) for positive demand D, order cost S and annual holding cost H.";
            default -> "Minimize total assigned quantity × unit cost. Each origin is bounded by capacity and each requirement must be met exactly.";
        };
    }

    private static Scenario demo(Type type) {
        if (type == Type.EOQ) return new Scenario(type, "units", "EGP", null, null,
                new Eoq(bd(10000),bd(100),bd(2),false,bd(500)), null);
        if (type == Type.LINEAR) return new Scenario(type, "kits", "EGP", new LinearProblem(Goal.MAXIMIZE,
                List.of(new Variable("Standard kits",bd(30),bd(0),null,true),new Variable("Premium kits",bd(50),bd(0),null,true)),
                List.of(new Constraint("Assembly hours",List.of(bd(1),bd(2)),null,bd(16)),
                        new Constraint("Packaging slots",List.of(bd(1),bd(1)),null,bd(10)))), null, null,
                Map.of("Standard kits",bd(10),"Premium kits",bd(0)));
        var names = switch (type) {
            case WAREHOUSE -> List.of("North warehouse","Central warehouse");
            case RESOURCE -> List.of("Internal team","Contract team");
            default -> List.of("Cairo","Giza","Alexandria");
        };
        int[] capacity = type == Type.WAREHOUSE ? new int[]{80,160} : type == Type.RESOURCE ? new int[]{24,48} : new int[]{200,400,1000};
        int[] cost = type == Type.WAREHOUSE ? new int[]{2,4} : type == Type.RESOURCE ? new int[]{60,95} : new int[]{5,7,12};
        int required = type == Type.WAREHOUSE ? 120 : type == Type.RESOURCE ? 40 : 500;
        var sources = new ArrayList<Supply>();
        var routes = new ArrayList<Route>();
        var baseline = new java.util.LinkedHashMap<String, BigDecimal>();
        for (int i=0;i<names.size();i++) {
            var name=names.get(i);
            sources.add(new Supply(name,bd(capacity[i])));
            routes.add(new Route(name,name,"Requirement",bd(cost[i])));
            baseline.put(name,bd(i==names.size()-1?required:0));
        }
        return new Scenario(type, type == Type.RESOURCE ? "hours" : "units", "EGP", null,
                new Allocation(sources,List.of(new Demand("Requirement",bd(required))),routes,true),null,baseline);
    }

    private static BigDecimal bd(int n) { return BigDecimal.valueOf(n); }
    private static BigDecimal quantity(JsonNode node) { return node.isNumber() ? node.decimalValue() : null; }
    private static String value(JsonNode node) { return node.isMissingNode() || node.isNull() ? "Unavailable" : node.asText(); }
    private static String show(BigDecimal n) { return n == null ? "—" : n.toPlainString(); }
    private static void metric(List<Metric> metrics, String name, Object value, String unit) {
        metrics.add(new Metric(name, value instanceof JsonNode node ? quantity(node) : (Number) value, unit));
    }
    private static BigDecimal decimal(String text, String key) {
        return decimal(text,key,false);
    }
    private static BigDecimal decimal(String text, String key, boolean allowZero) {
        var match = Pattern.compile("\\b" + key + ":([0-9]{1,9}(?:\\.[0-9]{1,4})?)(?=\\s|$|[?؟])").matcher(text);
        if (!match.find()) {
            if (text.contains(key + ":")) throw new IllegalArgumentException("Enter a valid " + key + " assumption.");
            return null;
        }
        var amount = new BigDecimal(match.group(1));
        if (!allowZero && amount.signum() <= 0) throw new IllegalArgumentException("Enter a positive " + key + " assumption.");
        return amount;
    }
    private static Integer number(String text, String key, int max) {
        var amount = decimal(text,key);
        if (amount == null) return null;
        if (amount.stripTrailingZeros().scale() > 0 || amount.compareTo(bd(max)) > 0)
            throw new IllegalArgumentException("Enter a whole " + key + " value within the supported range.");
        return amount.intValue();
    }
}
