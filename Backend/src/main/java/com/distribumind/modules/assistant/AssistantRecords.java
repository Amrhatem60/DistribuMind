package com.distribumind.modules.assistant;

import com.distribumind.modules.assistant.AssistantAnalysis.Row;
import com.distribumind.modules.assistant.AssistantQueries.Context;
import com.distribumind.modules.assistant.AssistantService.Metric;
import com.distribumind.modules.delivery.presentation.controller.DeliveryPlanController;
import com.distribumind.modules.finance.presentation.controller.BillingController;
import com.distribumind.modules.procurement.presentation.controller.PurchaseOrderController;
import com.distribumind.modules.sales.presentation.controller.SalesOrderController;
import com.distribumind.shared.exception.NotFoundException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import static com.distribumind.modules.assistant.AssistantQuestion.Intent.*;

@Component
class AssistantRecords {
    private enum Entity {
        PRODUCT("products","sku"), WAREHOUSE("warehouses","code"), CUSTOMER("customers","code"), SUPPLIER("suppliers","name"),
        ORDER("sales_orders","order_number"), INVOICE("invoices","invoice_number"),
        PO("purchase_orders","po_number"), PLAN("delivery_plans","plan_number");
        final String table;
        final String key;
        Entity(String table, String key) { this.table=table; this.key=key; }
    }

    private final JdbcTemplate jdbc;
    private final SalesOrderController sales;
    private final BillingController billing;
    private final PurchaseOrderController purchases;
    private final DeliveryPlanController deliveries;

    AssistantRecords(JdbcTemplate jdbc, SalesOrderController sales, BillingController billing,
                     PurchaseOrderController purchases, DeliveryPlanController deliveries) {
        this.jdbc=jdbc;
        this.sales=sales;
        this.billing=billing;
        this.purchases=purchases;
        this.deliveries=deliveries;
    }

    AssistantQuestion resolve(AssistantQuestion q) {
        var filters = new LinkedHashMap<>(q.filters());
        if (Set.of(FORECAST,FORECAST_SCAN,INVENTORY,STOCK_ALERTS,SALES,PRODUCTS,CUSTOMERS,PRODUCT_CONTRIBUTION,
                PROFITABILITY, PROCUREMENT,OPEN_ORDERS,STOCK_MOVEMENTS,DELIVERY,WHAT_IF).contains(q.intent())) {
            if (!filters.containsKey("warehouse")) {
                String site = byName(Entity.WAREHOUSE,q.text());
                if (site == null) {
                    if (Pattern.compile("\\b(?:in|at) cairo\\b|في القاهرة|فى القاهرة").matcher(q.text()).find()) site="cai";
                    else if (Pattern.compile("\\b(?:in|at) giza\\b|في الجيزة|فى الجيزة").matcher(q.text()).find()) site="gza";
                    else if (Pattern.compile("\\b(?:in|at) alexandria\\b|في الإسكندرية|في اسكندرية").matcher(q.text()).find()) site="alx";
                }
                if (site != null) filters.put("warehouse",site);
            }
        }
        if (Set.of(FORECAST,EMBEDDED_OPTIMIZATION,PROCUREMENT_OPTIMIZATION,INVENTORY,STOCK_ALERTS,SALES,PRODUCTS,PRODUCT_CONTRIBUTION,PROFITABILITY,
                PROCUREMENT,STOCK_MOVEMENTS,WHAT_IF).contains(q.intent()) && !filters.containsKey("product")) {
            String text=q.text().replace("المياه المعدنية","mineral water").replace("مياه معدنية","mineral water");
            String product=byName(Entity.PRODUCT,text);
            if (product != null) filters.put("product",product);
        }
        if (Set.of(SALES,CUSTOMERS,RECEIVABLES,CASH,CUSTOMER_CREDITS,OPEN_ORDERS,WHAT_IF).contains(q.intent()) && !filters.containsKey("customer")) {
            String customer=byName(Entity.CUSTOMER,q.text());
            if (customer != null) filters.put("customer",customer);
        }
        if (Set.of(PROCUREMENT,SUPPLIER).contains(q.intent()) && !filters.containsKey("supplier")) {
            String supplier=byName(Entity.SUPPLIER,q.text());
            if (supplier != null) filters.put("supplier",supplier);
        }
        return q.withFilters(filters);
    }

    private String byName(Entity entity,String text) {
        var matches=jdbc.queryForList("""
                SELECT lower(%s) FROM %s
                WHERE length(trim(name))>=4 AND strpos(?, ' ' || lower(trim(name)) || ' ') > 0
                ORDER BY length(trim(name)) DESC, lower(%s) LIMIT 2
                """.formatted(entity.key, entity.table, entity.key),String.class,
                " "+text.replaceAll("[?,.!،؟]", " ").replaceAll("\\s+"," ")+" ");
        if(matches.size()>1) throw new IllegalArgumentException("More than one matching "+entity.name().toLowerCase(java.util.Locale.ROOT)+". Enter its exact name or code.");
        return matches.stream().findFirst().orElse(null);
    }

    UUID supplier(String value) { return find(Entity.SUPPLIER,value); }

    private UUID find(Entity entity, String value) {
        if (value == null) return null;
        var matches=jdbc.queryForList("SELECT id FROM "+entity.table+" WHERE lower("+entity.key+")=? LIMIT 2",UUID.class,value);
        if(matches.size()!=1) throw new NotFoundException("Record or scope unavailable.");
        return matches.get(0);
    }

    Context lookup(AssistantQuestion q) {
        var entity = switch(q.intent()) {
            case SALES_ORDER -> Entity.ORDER;
            case INVOICE -> Entity.INVOICE;
            case PURCHASE_ORDER -> Entity.PO;
            case DELIVERY_PLAN -> Entity.PLAN;
            default -> throw new IllegalArgumentException("Choose a supported record type.");
        };
        String key=entity.name().toLowerCase(java.util.Locale.ROOT);
        String number=q.filters().get(key);
        if(number==null) {
            var match=Pattern.compile("\\b[a-z]{2,8}-[a-z0-9-]*[0-9][a-z0-9-]*\\b").matcher(q.text());
            if(match.find()) number=match.group();
        }
        if(number==null) return AssistantQueries.empty(q,"Enter the exact record number with "+key+":NUMBER.");
        var auth=SecurityContextHolder.getContext().getAuthentication();
        var id=find(entity,number);
        var rows=new ArrayList<Row>();
        var metrics=new ArrayList<Metric>();
        String status;
        String path;
        switch(entity) {
            case ORDER -> {
                var detail=sales.get(id,auth);
                status=detail.order().status(); path="/sales-orders";
                metrics.add(new Metric("Order total",detail.order().totalAmount(),"EGP"));
                for(var line:detail.items().stream().limit(8).toList()) {
                    rows.add(new Row("Order line",line.quantity().toPlainString(),
                            "Fulfilled "+line.fulfilledQty().toPlainString()+" · Reserved "+line.reservedQty().toPlainString()));
                }
            }
            case INVOICE -> {
                var detail=billing.invoice(id,auth);
                var invoice=detail.invoice();
                status=invoice.effectiveStatus(); path="/invoices";
                metrics.add(new Metric("Invoice total",invoice.total(),"EGP"));
                metrics.add(new Metric("Allocated payments",invoice.allocated(),"EGP"));
                metrics.add(new Metric("Approved credits",invoice.approvedCredits(),"EGP"));
                metrics.add(new Metric("Outstanding",invoice.outstanding(),"EGP"));
                rows.add(new Row("Issue date",String.valueOf(invoice.issueDate()),"Due "+invoice.dueDate()));
                for(var line:detail.items().stream().limit(8).toList()) {
                    rows.add(new Row("Invoice line",line.total().toPlainString()+" EGP","Quantity "+line.quantity().toPlainString()));
                }
            }
            case PO -> {
                var order=purchases.get(id);
                status=order.status(); path="/purchase-orders";
                metrics.add(new Metric("Purchase subtotal",order.subtotal(),"EGP"));
                for(var line:order.items().stream().limit(8).toList()) {
                    rows.add(new Row(line.sku(),String.valueOf(line.outstandingQuantity()),"Outstanding quantity"));
                }
            }
            case PLAN -> {
                var plan=deliveries.get(id,auth);
                status=plan.status(); path="/deliveries";
                metrics.add(new Metric("Total stops",plan.stops().size(),"count"));
                plan.stops().stream().limit(8).forEach(stop -> rows.add(new Row("Stop "+stop.sequence(),stop.status(),"")));
            }
            default -> throw new IllegalArgumentException("Choose a supported record type.");
        }
        return new Context(q.from(),q.to(),metrics,"Authorized ERP record",number.toUpperCase(java.util.Locale.ROOT),
                "Current record status. Up to eight detail rows.",new AssistantAnalysis("RECORD",status,path,List.of(),List.of(),rows),null);
    }

    Context outstanding(AssistantQuestion q, UUID warehouse, UUID customer) {
        var metrics=jdbc.query("""
              SELECT count(*) AS open, count(*) FILTER (WHERE status='PARTIALLY_FULFILLED') AS partial
              FROM sales_orders WHERE status IN ('CONFIRMED','PARTIALLY_FULFILLED')
              AND (CAST(? AS uuid) IS NULL OR warehouse_id=?)
              AND (CAST(? AS uuid) IS NULL OR customer_id=?)
              """,(rs,i)->List.of(new Metric("Confirmed or partially fulfilled orders",rs.getLong("open"),"count"),
                new Metric("Partially fulfilled orders",rs.getLong("partial"),"count")),warehouse,warehouse,customer,customer).get(0);
        return new Context(q.from(),q.to(),metrics,"Sales Orders",q.filters().toString(),"Current outstanding order counts.",
                new AssistantAnalysis("RECORD","OPEN_ORDERS","/sales-orders",List.of(),List.of(),List.of()),null);
    }

    Context credits(AssistantQuestion q, UUID customer) {
        if(customer==null) return AssistantQueries.empty(q,"Choose a customer using customer:CODE.");
        var credits=billing.credits(customer);
        BigDecimal original=credits.stream().map(row->row.originalAmount()).reduce(BigDecimal.ZERO,BigDecimal::add);
        BigDecimal available=credits.stream().map(row->row.remaining()).reduce(BigDecimal.ZERO,BigDecimal::add);
        return new Context(q.from(),q.to(),List.of(new Metric("Applied customer credits",original.subtract(available),"EGP"),
                new Metric("Available customer credits",available,"EGP")),"Managed customer credit ledger",q.filters().get("customer"),
                "Available note balances are distinct from remaining borrowing capacity.",
                new AssistantAnalysis("RECORD","CUSTOMER_CREDIT","/payments",List.of(),List.of(),List.of()),null);
    }
}
