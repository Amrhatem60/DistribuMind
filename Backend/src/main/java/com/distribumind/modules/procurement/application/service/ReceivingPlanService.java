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
    private final ReplacementCommitments replacements;

    public ReceivingPlanService(JdbcTemplate jdbc, WarehouseAccess access, PurchaseOrderRepository orders,
                               GoodsReceiptRepository receipts, IndependentApproval reviews, AuditService audit,
                               ObjectMapper json, ReplacementCommitments replacements) {
        this.jdbc = jdbc;
        this.access = access;
        this.orders = orders;
        this.receipts = receipts;
        this.reviews = reviews;
        this.audit = audit;
        this.json = json;
        this.replacements = replacements;
    }

    public record Allocation(@NotNull UUID lineId, @NotNull UUID warehouseId,
                             @NotNull @DecimalMin("0.001") @Digits(integer=13,fraction=3) BigDecimal quantity) {}
    public record Proposal(UUID expectedRevision, UUID defaultWarehouseId, @NotBlank @Size(max=500) String reason,
                           @NotNull List<@NotNull @Valid Allocation> allocations) {}
    public enum ReconciliationAction { REALLOCATE, CLOSE }
    public record ReconciliationRequest(@NotNull ReconciliationAction action, @NotNull @Valid Proposal plan,
                                        @NotBlank @Size(max=500) String commitmentEvidence) {}
    private record Reconciliation(ReconciliationAction action, String status, String snapshot) {}
    public record Revision(UUID id, String state, UUID defaultWarehouseId, String reason,
                           UUID requester, UUID approvedBy, List<Allocation> allocations,
                           String reconciliationAction, String commitmentEvidence, String priorStatus) {}

    @Transactional(readOnly=true)
    public List<Revision> history(UUID order) {
        return jdbc.query("""
                SELECT p.*,r.requester,r.approved_by,r.payload::text AS allocation_lines,
                       b3.action,b3.commitment_evidence,b3.prior_status
                FROM receiving_plans p JOIN operation_reviews r ON r.record_id=p.id AND r.operation='RECEIVING_PLAN'
                LEFT JOIN procurement_reconciliation_plans b3 ON b3.plan_id=p.id
                WHERE p.purchase_order_id=? ORDER BY p.created_at DESC,p.id
                """, (rs,n) -> new Revision(rs.getObject("id",UUID.class),rs.getString("state"),
                rs.getObject("default_warehouse_id",UUID.class),rs.getString("reason"),
                rs.getObject("requester",UUID.class),rs.getObject("approved_by",UUID.class),
                decode(rs.getString("allocation_lines")),rs.getString("action"),rs.getString("commitment_evidence"),
                rs.getString("prior_status")),order);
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
        if (hasCompensation(po.getId())) {
            throw new ConflictException("Use receiving reconciliation for an order with compensated receipts");
        }
        if (po.getStatus()!=PurchaseOrderStatus.DRAFT && !po.getStatus().allowsReceiving()) {
            throw new ConflictException("Receiving plans can be proposed on drafts and open approved orders");
        }
        return propose(po,request,null);
    }

    public UUID proposeReconciliation(UUID orderId, ReconciliationRequest request) {
        PurchaseOrder po = lock(orderId);
        if (!hasCompensation(orderId) || !(po.getStatus().allowsReceiving()
                || po.getStatus()==PurchaseOrderStatus.RECEIVED || po.getStatus()==PurchaseOrderStatus.CLOSED)) {
            throw new ConflictException("This order does not have a supported receipt reconciliation");
        }
        return propose(po,request.plan(),request);
    }

    private UUID propose(PurchaseOrder po, Proposal request, ReconciliationRequest reconciliation) {
        UUID orderId = po.getId();
        var latest = jdbc.queryForList("""
                SELECT id FROM receiving_plans WHERE purchase_order_id=? ORDER BY created_at DESC,id LIMIT 1
                """, UUID.class,orderId).stream().findFirst().orElse(null);
        if (!Objects.equals(latest,request.expectedRevision())) throw new ConflictException("Refresh the receiving plan before changing it");
        boolean close = reconciliation != null && reconciliation.action()==ReconciliationAction.CLOSE;
        List<Allocation> rows = close ? List.of() : validate(po,request.allocations(),request.defaultWarehouseId(),reconciliation!=null);
        if (close && (!request.allocations().isEmpty() || request.defaultWarehouseId()!=null)) {
            throw new ConflictException("A close request cannot grant receiving allocations");
        }
        if (close) orderSites(po.getId()).forEach(site -> access.requireCompanyOperation(site,"PURCHASING"));
        rows.stream().map(Allocation::warehouseId).distinct().sorted().forEach(w -> access.requireCompanyOperation(w,"PURCHASING"));
        UUID id = UUID.randomUUID();
        jdbc.update("UPDATE receiving_plans SET state='SUPERSEDED' WHERE purchase_order_id=? AND state='PROPOSED'",orderId);
        jdbc.update("""
                INSERT INTO receiving_plans(id,purchase_order_id,default_warehouse_id,reason,state)
                VALUES (?,?,?,?,'PROPOSED')
                """,id,orderId,request.defaultWarehouseId(),request.reason().strip());
        if (reconciliation!=null) {
            jdbc.update("""
                    INSERT INTO procurement_reconciliation_plans(plan_id,prior_status,action,commitment_evidence,receipt_snapshot)
                    VALUES (?,?,?,?,CAST(? AS jsonb))
                    """,id,po.getStatus().name(),reconciliation.action().name(),reconciliation.commitmentEvidence().strip(),snapshot(po.getId()));
        }
        reviews.request("RECEIVING_PLAN",id,"PURCHASING",null,rows);
        audit.record(access.actor(),"RECEIVING_PLAN_PROPOSED","PURCHASE_ORDER",orderId.toString(),id+" "+request.reason().strip());
        return id;
    }

    private List<Allocation> validate(PurchaseOrder po,List<Allocation> input,UUID fallback,boolean reconciled) {
        var byLine = new HashMap<UUID,List<Allocation>>();
        for (var row : input) byLine.computeIfAbsent(row.lineId(),ignored -> new ArrayList<>()).add(row);
        var result = new ArrayList<Allocation>();
        for (var line : po.getItems()) {
            BigDecimal remaining = line.getQuantity().subtract(reconciled ? netPhysical(line.getId()) : receipts.sumReceivedForOrderItem(line.getId()));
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
        return line.getQuantity().subtract(netPhysical(line.getId()));
    }

    public BigDecimal netPhysical(UUID line) {
        return jdbc.queryForObject("""
                SELECT coalesce(sum(gross_physical-compensated_accepted-compensated_rejected),0)
                FROM procurement_line_receipt_totals WHERE line_id=?
                """,BigDecimal.class,line);
    }

    public boolean hasCompensation(UUID order) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM receipt_compensations c JOIN goods_receipt_items i ON i.id=c.receipt_item_id
                JOIN goods_receipts g ON g.id=i.goods_receipt_id WHERE g.purchase_order_id=?)
                """,Boolean.class,order));
    }

    private String snapshot(UUID order) {
        return jdbc.queryForObject("""
                SELECT coalesce(jsonb_agg(to_jsonb(t) ORDER BY t.line_id,t.warehouse_id),'[]'::jsonb)::text
                FROM procurement_line_receipt_totals t JOIN purchase_order_items i ON i.id=t.line_id
                WHERE i.purchase_order_id=?
                """,String.class,order);
    }

    private List<UUID> orderSites(UUID order) {
        return jdbc.queryForList("""
                SELECT warehouse_id FROM goods_receipts WHERE purchase_order_id=? AND status='POSTED'
                UNION SELECT a.warehouse_id FROM receiving_allocations a JOIN receiving_plans p ON p.id=a.plan_id
                WHERE p.purchase_order_id=? AND p.state='ACTIVE' ORDER BY warehouse_id
                """,UUID.class,order,order);
    }

    public UUID pending(UUID order) {
        return jdbc.queryForList("SELECT id FROM receiving_plans WHERE purchase_order_id=? AND state='PROPOSED'",
                UUID.class,order).stream().findFirst().orElseThrow(() -> new ConflictException("Purchasing must propose receiving allocations first"));
    }

    public void approveAmendment(UUID order, UUID revision) {
        replacements.lockForApproval(order);
        PurchaseOrder po = lock(order);
        if (!po.getStatus().allowsReceiving() && reconciliation(revision)==null) {
            throw new ConflictException("Approve the initial allocation with the submitted order");
        }
        activate(po,revision);
    }

    private Reconciliation reconciliation(UUID revision) {
        return jdbc.query("""
                SELECT action,prior_status,receipt_snapshot::text FROM procurement_reconciliation_plans WHERE plan_id=?
                """,(rs,row)->new Reconciliation(ReconciliationAction.valueOf(rs.getString(1)),rs.getString(2),rs.getString(3)),revision)
                .stream().findFirst().orElse(null);
    }

    void activate(PurchaseOrder po, UUID revision) {
        if (!pending(po.getId()).equals(revision)) throw new ConflictException("This proposal has been superseded");
        var proposal = history(po.getId()).stream().filter(r -> r.id().equals(revision)).findFirst().orElseThrow();
        reviews.lockParticipants("RECEIVING_PLAN", revision);
        var reconciliation = reconciliation(revision);
        if (reconciliation!=null && (!reconciliation.status().equals(po.getStatus().name())
                || !reconciliation.snapshot().equals(snapshot(po.getId())))) {
            throw new ConflictException("Purchase order or receipt facts changed. Submit a new reconciliation proposal.");
        }
        if (reconciliation==null && hasCompensation(po.getId())) {
            throw new ConflictException("Receipt compensation requires a new reconciliation proposal");
        }
        boolean close = reconciliation!=null && reconciliation.action()==ReconciliationAction.CLOSE;
        if (reconciliation!=null && !close) replacements.requireReady(po.getId(),true);
        var rows = close ? List.<Allocation>of() : validate(po,proposal.allocations(),null,reconciliation!=null);
        var sites = close ? orderSites(po.getId()) : rows.stream().map(Allocation::warehouseId).distinct().sorted().toList();
        for (UUID site : sites) {
            access.requireCommercialSite(site);
            if (!Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM current_warehouse_assignments WHERE user_id=? AND warehouse_id=?)
                        OR EXISTS (
                            SELECT 1 FROM operation_reviews review
                            JOIN users u ON u.id=review.requester AND u.is_active
                            JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
                            WHERE review.operation='RECEIVING_PLAN' AND review.record_id=?
                              AND review.requester=? AND review.requester_role='SUPER_ADMIN'
                              AND r.name='SUPER_ADMIN')
                    """,Boolean.class,proposal.requester(),site,revision,proposal.requester()))) {
                throw new ConflictException("Purchasing assignment changed. A new proposal is required.");
            }
        }
        reviews.approve("RECEIVING_PLAN",revision,"MANAGER",rows);
        jdbc.update("UPDATE receiving_plans SET state='SUPERSEDED' WHERE purchase_order_id=? AND state='ACTIVE'",po.getId());
        for (var row : rows) jdbc.update("""
                INSERT INTO receiving_allocations(plan_id,order_item_id,warehouse_id,quantity) VALUES (?,?,?,?)
                """,revision,row.lineId(),row.warehouseId(),row.quantity());
        jdbc.update("UPDATE receiving_plans SET state=? WHERE id=?",close ? "SUPERSEDED" : "ACTIVE",revision);
        if (reconciliation!=null) {
            boolean received = po.getItems().stream().anyMatch(i -> netPhysical(i.getId()).signum()>0);
            po.setStatus(close ? PurchaseOrderStatus.CLOSED : received ? PurchaseOrderStatus.PARTIALLY_RECEIVED : PurchaseOrderStatus.APPROVED);
        }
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

    public record ReceiptTotals(BigDecimal grossPhysical, BigDecimal grossAccepted, BigDecimal grossRejected,
            BigDecimal compensatedAccepted, BigDecimal compensatedRejected, BigDecimal netPhysical,
            BigDecimal netAccepted, BigDecimal receivingAuthority, BigDecimal commercialOutstanding,
            BigDecimal freeReplacementCoverage, BigDecimal paidReplacementQuantity, boolean reconciliationNeeded) {}

    public ReceiptTotals totals(PurchaseOrderItem item, boolean commercial) {
        return totals(item, commercial, null);
    }

    public ReceiptTotals totals(PurchaseOrderItem item, boolean commercial, UUID receiptSite) {
        UUID line=item.getId();
        UUID actor=access.actor();
        return jdbc.queryForObject("""
            WITH RECURSIVE totals AS (
                SELECT coalesce(sum(gross_physical),0) physical,coalesce(sum(gross_accepted),0) accepted,
                       coalesce(sum(gross_rejected),0) rejected,coalesce(sum(compensated_accepted),0) ca,
                       coalesce(sum(compensated_rejected),0) cr FROM procurement_line_receipt_totals t
                WHERE t.line_id=? AND (CAST(? AS uuid) IS NULL OR t.warehouse_id=?) AND (? OR EXISTS (SELECT 1 FROM current_warehouse_assignments m
                    WHERE m.user_id=? AND m.warehouse_id=t.warehouse_id))
            ), quota AS (
                SELECT coalesce(sum(a.remaining),0) available FROM receiving_allocation_balances a
                JOIN receiving_plans p ON p.id=a.plan_id JOIN purchase_orders o ON o.id=p.purchase_order_id
                WHERE a.order_item_id=? AND (CAST(? AS uuid) IS NULL OR a.warehouse_id=?) AND p.state='ACTIVE' AND o.status IN ('APPROVED','PARTIALLY_RECEIVED')
                  AND (? OR EXISTS (SELECT 1 FROM current_warehouse_assignments m
                       WHERE m.user_id=? AND m.warehouse_id=a.warehouse_id))
            ), lineage AS (
                SELECT l.replacement_line_id AS line, l.arrangement AS root_arrangement
                FROM procurement_replacement_links l JOIN purchase_order_items i ON i.id=l.replacement_line_id
                JOIN purchase_orders p ON p.id=i.purchase_order_id WHERE l.original_line_id=?
                  AND p.status NOT IN ('DRAFT','SUBMITTED','CANCELLED')
                UNION ALL
                SELECT child.replacement_line_id, parent.root_arrangement FROM lineage parent
                JOIN procurement_replacement_links child ON child.original_line_id=parent.line AND child.arrangement='FREE'
                JOIN purchase_order_items i ON i.id=child.replacement_line_id JOIN purchase_orders p ON p.id=i.purchase_order_id
                WHERE p.status NOT IN ('DRAFT','SUBMITTED','CANCELLED')
            ), replacement AS (
                SELECT coalesce(sum(r.fulfilled+r.available) FILTER (WHERE root_arrangement='FREE'),0) free,
                       coalesce(sum(r.fulfilled+r.available) FILTER (WHERE root_arrangement='PAID'),0) paid,
                       coalesce(sum(r.fulfilled) FILTER (WHERE root_arrangement='FREE'),0) fulfilled
                FROM lineage l CROSS JOIN LATERAL (
                    SELECT coalesce((SELECT sum(gross_accepted-compensated_accepted)
                        FROM procurement_line_receipt_totals WHERE line_id=l.line),0) fulfilled,
                        coalesce((SELECT sum(a.remaining) FROM receiving_allocation_balances a
                        JOIN receiving_plans p ON p.id=a.plan_id AND p.state='ACTIVE'
                        JOIN purchase_orders o ON o.id=p.purchase_order_id AND o.status IN ('APPROVED','PARTIALLY_RECEIVED')
                        WHERE a.order_item_id=l.line),0) available
                ) r
            )
            SELECT physical,accepted,rejected,ca,cr,physical-ca-cr,accepted-ca,available,
                CASE WHEN NOT ? THEN NULL WHEN po.status IN ('CANCELLED','DRAFT','SUBMITTED') OR EXISTS (
                    SELECT 1 FROM procurement_replacement_links l WHERE l.replacement_line_id=i.id AND l.arrangement='FREE')
                    OR (po.status='CLOSED' AND NOT needs_review) THEN 0
                    ELSE greatest(0,i.quantity-(accepted-ca)-fulfilled) END,free,paid,needs_review
            FROM totals CROSS JOIN quota CROSS JOIN replacement CROSS JOIN purchase_order_items i
            JOIN purchase_orders po ON po.id=i.purchase_order_id
            CROSS JOIN LATERAL (SELECT EXISTS (SELECT 1 FROM goods_receipt_items ri JOIN receipt_compensations rc
                  ON rc.receipt_item_id=ri.id WHERE ri.purchase_order_item_id=i.id
                    AND rc.posted_at>coalesce((SELECT max(rev.approved_at) FROM procurement_reconciliation_plans plan
                    JOIN receiving_plans rp ON rp.id=plan.plan_id JOIN operation_reviews rev
                    ON rev.record_id=rp.id AND rev.operation='RECEIVING_PLAN' WHERE rp.purchase_order_id=po.id),'-infinity')) needs_review) review
            WHERE i.id=?
            """,(r,n)->new ReceiptTotals(r.getBigDecimal(1),r.getBigDecimal(2),r.getBigDecimal(3),r.getBigDecimal(4),
                r.getBigDecimal(5),r.getBigDecimal(6),r.getBigDecimal(7),r.getBigDecimal(8),r.getBigDecimal(9),
                commercial?r.getBigDecimal(10):null,commercial?r.getBigDecimal(11):null,commercial&&r.getBoolean(12)),
                line,receiptSite,receiptSite,commercial,actor,line,receiptSite,receiptSite,commercial,actor,line,commercial,line);
    }

    public record Balance(UUID lineId, UUID warehouseId, BigDecimal remaining) {}
    @Transactional(readOnly=true)
    public List<Balance> available(UUID order) {
        return jdbc.query("""
                SELECT a.order_item_id,a.warehouse_id,a.remaining FROM receiving_allocation_balances a
                JOIN receiving_plans p ON p.id=a.plan_id
                JOIN purchase_orders po ON po.id=p.purchase_order_id
                WHERE p.purchase_order_id=? AND p.state='ACTIVE' AND a.remaining>0 AND po.status IN ('APPROVED','PARTIALLY_RECEIVED') AND (? OR EXISTS
                (SELECT 1 FROM current_warehouse_assignments m WHERE m.user_id=? AND m.warehouse_id=a.warehouse_id))
                ORDER BY a.order_item_id,a.warehouse_id
                """,(rs,i)->new Balance(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getBigDecimal(3)),order,access.hasRole("SUPER_ADMIN"),access.actor());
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
