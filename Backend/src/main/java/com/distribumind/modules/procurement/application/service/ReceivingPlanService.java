package com.distribumind.modules.procurement.application.service;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.procurement.domain.model.PurchaseOrder;
import com.distribumind.modules.procurement.domain.model.PurchaseOrderItem;
import com.distribumind.modules.procurement.domain.model.PurchaseOrderStatus;
import com.distribumind.modules.procurement.infrastructure.persistence.repository.PurchaseOrderRepository;
import com.distribumind.modules.procurement.infrastructure.persistence.repository.receiving.GoodsReceiptRepository;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.distribumind.shared.approval.IndependentApproval;
import com.distribumind.shared.exception.ConflictException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
@Transactional
public class ReceivingPlanService {
    private final JdbcTemplate jdbc;
    private final WarehouseAccess access;
    private final PurchaseOrderRepository orders;
    private final GoodsReceiptRepository receipts;
    private final IndependentApproval reviews;
    private final AuditService audit;
    private final ObjectMapper json;

    public ReceivingPlanService(JdbcTemplate jdbc, WarehouseAccess access, PurchaseOrderRepository orders,
                               GoodsReceiptRepository receipts, IndependentApproval reviews, AuditService audit,
                               ObjectMapper json) {
        this.jdbc = jdbc;
        this.access = access;
        this.orders = orders;
        this.receipts = receipts;
        this.reviews = reviews;
        this.audit = audit;
        this.json = json;
    }

    public record Allocation(@NotNull UUID lineId, @NotNull UUID warehouseId,
                             @NotNull @DecimalMin("0.001") @Digits(integer=13,fraction=3) BigDecimal quantity) {}
    public record Proposal(UUID expectedRevision, UUID defaultWarehouseId, @NotBlank @Size(max=500) String reason,
                           @NotNull List<@NotNull @Valid Allocation> allocations) {}
    public record Revision(UUID id, String state, UUID defaultWarehouseId, String reason,
                           UUID requester, UUID approvedBy, List<Allocation> allocations) {}

    @Transactional(readOnly=true)
    public List<Revision> history(UUID order) {
        return jdbc.query("""
                SELECT p.*,r.requester,r.approved_by,r.payload::text AS allocation_lines
                FROM receiving_plans p JOIN operation_reviews r ON r.record_id=p.id AND r.operation='RECEIVING_PLAN'
                WHERE p.purchase_order_id=? ORDER BY p.created_at DESC,p.id
                """, (rs,n) -> new Revision(rs.getObject("id",UUID.class),rs.getString("state"),
                rs.getObject("default_warehouse_id",UUID.class),rs.getString("reason"),
                rs.getObject("requester",UUID.class),rs.getObject("approved_by",UUID.class),
                decode(rs.getString("allocation_lines"))),order);
    }

    private List<Allocation> decode(String payload) {
        try {
            return json.readValue(payload,new TypeReference<List<Allocation>>(){});
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Invalid saved receiving allocation",e);
        }
    }

    public UUID propose(UUID orderId, Proposal request) {
        PurchaseOrder po = lock(orderId);
        if (po.getStatus()!=PurchaseOrderStatus.DRAFT && !po.getStatus().allowsReceiving()) {
            throw new ConflictException("Receiving plans can be proposed on drafts and open approved orders");
        }
        var latest = jdbc.queryForList("""
                SELECT id FROM receiving_plans WHERE purchase_order_id=? ORDER BY created_at DESC,id LIMIT 1
                """, UUID.class,orderId).stream().findFirst().orElse(null);
        if (!Objects.equals(latest,request.expectedRevision())) throw new ConflictException("Refresh the receiving plan before changing it");
        List<Allocation> rows = validate(po,request.allocations(),request.defaultWarehouseId());
        rows.stream().map(Allocation::warehouseId).distinct().sorted().forEach(w -> access.requireOperation(w,"PURCHASING"));
        UUID id = UUID.randomUUID();
        jdbc.update("UPDATE receiving_plans SET state='SUPERSEDED' WHERE purchase_order_id=? AND state='PROPOSED'",orderId);
        jdbc.update("""
                INSERT INTO receiving_plans(id,purchase_order_id,default_warehouse_id,reason,state)
                VALUES (?,?,?,?,'PROPOSED')
                """,id,orderId,request.defaultWarehouseId(),request.reason().strip());
        reviews.request("RECEIVING_PLAN",id,"PURCHASING",null,rows);
        audit.record(access.actor(),"RECEIVING_PLAN_PROPOSED","PURCHASE_ORDER",orderId.toString(),id+" "+request.reason().strip());
        return id;
    }

    private List<Allocation> validate(PurchaseOrder po,List<Allocation> input,UUID fallback) {
        var byLine = new HashMap<UUID,List<Allocation>>();
        for (var row : input) byLine.computeIfAbsent(row.lineId(),ignored -> new ArrayList<>()).add(row);
        var result = new ArrayList<Allocation>();
        for (var line : po.getItems()) {
            BigDecimal remaining = line.getQuantity().subtract(receipts.sumReceivedForOrderItem(line.getId()));
            var rows = byLine.remove(line.getId());
            if (remaining.signum()==0 && rows==null) continue;
            if (rows==null && fallback!=null && remaining.signum()>0) {
                rows = List.of(new Allocation(line.getId(),fallback,remaining));
            }
            if (rows==null || rows.stream().map(Allocation::quantity).reduce(BigDecimal.ZERO,BigDecimal::add).compareTo(remaining)!=0) {
                throw new ConflictException("Allocate exactly the outstanding physical quantity for every order line");
            }
            var sites = new HashSet<UUID>();
            for (var row : rows) {
                if (!sites.add(row.warehouseId()) || (!line.getProduct().getUnit().isAllowsDecimal()
                        && row.quantity().stripTrailingZeros().scale()>0)) throw new ConflictException("Invalid warehouse split or unit quantity");
                result.add(row);
            }
        }
        if (!byLine.isEmpty() || result.isEmpty()) throw new ConflictException("The order lines changed or have no outstanding quantity");
        result.sort(Comparator.comparing(Allocation::lineId).thenComparing(Allocation::warehouseId));
        return result;
    }

    public BigDecimal outstanding(PurchaseOrderItem line) {
        return line.getQuantity().subtract(receipts.sumReceivedForOrderItem(line.getId()));
    }

    public UUID pending(UUID order) {
        return jdbc.queryForList("SELECT id FROM receiving_plans WHERE purchase_order_id=? AND state='PROPOSED'",
                UUID.class,order).stream().findFirst().orElseThrow(() -> new ConflictException("Purchasing must propose receiving allocations first"));
    }

    public void approveAmendment(UUID order, UUID revision) {
        PurchaseOrder po = lock(order);
        if (!po.getStatus().allowsReceiving()) throw new ConflictException("Approve the initial allocation with the submitted order");
        activate(po,revision);
    }

    void activate(PurchaseOrder po, UUID revision) {
        if (!pending(po.getId()).equals(revision)) throw new ConflictException("This proposal has been superseded");
        var proposal = history(po.getId()).stream().filter(r -> r.id().equals(revision)).findFirst().orElseThrow();
        reviews.lockParticipants("RECEIVING_PLAN", revision);
        var rows = validate(po,proposal.allocations(),null);
        for (UUID site : rows.stream().map(Allocation::warehouseId).distinct().sorted().toList()) {
            access.requireCommercialSite(site);
            if (!Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM current_warehouse_assignments WHERE user_id=? AND warehouse_id=?)
                    """,Boolean.class,proposal.requester(),site))) throw new ConflictException("Purchasing assignment changed. A new proposal is required.");
        }
        reviews.approve("RECEIVING_PLAN",revision,"MANAGER",rows);
        jdbc.update("UPDATE receiving_plans SET state='SUPERSEDED' WHERE purchase_order_id=? AND state='ACTIVE'",po.getId());
        for (var row : rows) jdbc.update("""
                INSERT INTO receiving_allocations(plan_id,order_item_id,warehouse_id,quantity) VALUES (?,?,?,?)
                """,revision,row.lineId(),row.warehouseId(),row.quantity());
        jdbc.update("UPDATE receiving_plans SET state='ACTIVE' WHERE id=?",revision);
        audit.record(access.actor(),"RECEIVING_PLAN_APPROVED","PURCHASE_ORDER",po.getId().toString(),revision.toString());
    }

    @Transactional(readOnly=true)
    public Map<UUID,BigDecimal> visibleLineQuantities(UUID order) {
        var result = new HashMap<UUID,BigDecimal>();
        jdbc.query("""
                SELECT line_id,sum(qty) FROM (
                    SELECT a.order_item_id line_id,a.remaining qty FROM receiving_allocation_balances a
                    JOIN receiving_plans p ON p.id=a.plan_id AND p.state='ACTIVE'
                    WHERE p.purchase_order_id=? AND EXISTS (SELECT 1 FROM current_warehouse_assignments m
                        WHERE m.user_id=? AND m.warehouse_id=a.warehouse_id)
                    UNION ALL
                    SELECT i.purchase_order_item_id,i.received_quantity FROM goods_receipts g
                    JOIN goods_receipt_items i ON i.goods_receipt_id=g.id
                    WHERE g.purchase_order_id=? AND g.status='POSTED' AND EXISTS (SELECT 1 FROM current_warehouse_assignments m
                        WHERE m.user_id=? AND m.warehouse_id=g.warehouse_id)
                ) visible GROUP BY line_id
                """,rs -> { result.put(rs.getObject(1,UUID.class),rs.getBigDecimal(2)); },order,access.actor(),order,access.actor());
        return result;
    }

    public record Balance(UUID lineId, UUID warehouseId, BigDecimal remaining) {}
    @Transactional(readOnly=true)
    public List<Balance> available(UUID order) {
        return jdbc.query("""
                SELECT a.order_item_id,a.warehouse_id,a.remaining FROM receiving_allocation_balances a
                JOIN receiving_plans p ON p.id=a.plan_id
                WHERE p.purchase_order_id=? AND p.state='ACTIVE' AND a.remaining>0 AND EXISTS
                (SELECT 1 FROM current_warehouse_assignments m WHERE m.user_id=? AND m.warehouse_id=a.warehouse_id)
                ORDER BY a.order_item_id,a.warehouse_id
                """,(rs,i)->new Balance(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getBigDecimal(3)),order,access.actor());
    }

    private PurchaseOrder lock(UUID order) {
        return orders.findDetailedByIdForUpdate(order).orElseThrow(WarehouseAccess::missing);
    }

    public UUID activeForSite(UUID order, UUID site) {
        return jdbc.queryForList("""
                SELECT p.id FROM receiving_plans p WHERE p.purchase_order_id=? AND p.state='ACTIVE'
                AND EXISTS (SELECT 1 FROM receiving_allocations a WHERE a.plan_id=p.id AND a.warehouse_id=?)
                """,UUID.class,order,site).stream().findFirst().orElseThrow(WarehouseAccess::missing);
    }

    public BigDecimal siteEntitlement(UUID order,UUID line,UUID site,BigDecimal posted) {
        return posted.add(jdbc.queryForObject("""
                SELECT COALESCE(sum(a.remaining),0) FROM receiving_allocation_balances a
                JOIN receiving_plans p ON p.id=a.plan_id AND p.state='ACTIVE'
                WHERE p.purchase_order_id=? AND a.order_item_id=? AND a.warehouse_id=?
                """,BigDecimal.class,order,line,site));
    }

    public void requireRemaining(UUID plan, UUID line, UUID site, BigDecimal quantity) {
        BigDecimal available = jdbc.queryForList("""
                SELECT remaining FROM receiving_allocation_balances WHERE plan_id=? AND order_item_id=? AND warehouse_id=?
                """,BigDecimal.class,plan,line,site).stream().findFirst().orElseThrow(WarehouseAccess::missing);
        if (quantity.compareTo(available)>0) throw new ConflictException("Quantity exceeds the remaining approved warehouse allocation");
    }
}
