package com.distribumind.modules.procurement.application.service;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.procurement.infrastructure.persistence.repository.PurchaseOrderRepository;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.distribumind.shared.exception.ConflictException;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReplacementCommitments {
    private final JdbcTemplate jdbc;
    private final PurchaseOrderRepository orders;
    private final WarehouseAccess access;
    private final AuditService audit;

    public ReplacementCommitments(JdbcTemplate jdbc, PurchaseOrderRepository orders, WarehouseAccess access, AuditService audit) {
        this.jdbc=jdbc;
        this.orders=orders;
        this.access=access;
        this.audit=audit;
    }

    public enum Arrangement { FREE, PAID }
    public record Request(@NotNull UUID replacementLine, @NotNull UUID originalLine, UUID rejectedReceiptLine,
                          @NotNull Arrangement arrangement, @NotNull UUID financeReviewer,
                          @NotBlank @Size(max=500) String commercialEvidence) {}
    public record Evidence(@NotBlank @Size(max=500) String costEvidence,
                           @NotNull @PositiveOrZero @Digits(integer=12,fraction=4) BigDecimal valuationUnitCost) {}
    public record Link(UUID orderId, UUID replacementLine, UUID originalLine, UUID rejectedReceiptLine,
                       Arrangement arrangement, BigDecimal quantity, UUID financeReviewer, boolean financeReviewed,
                       String commercialEvidence, BigDecimal commercialUnitPrice, String costEvidence) {}
    public record Reviewer(UUID id, String name) {}
    private record Terms(UUID order, UUID supplier, UUID product, String status, BigDecimal quantity,
                         BigDecimal cost, UUID preparedBy) {}
    private record Review(Link link, UUID requester) {}

    @Transactional(readOnly=true)
    public List<Reviewer> eligibleReviewers(UUID order) {
        UUID actor=access.actor();
        boolean authorized=Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM purchase_orders p JOIN users u ON u.id=p.prepared_by AND u.is_active
                    JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id AND r.name IN ('PURCHASING','SUPER_ADMIN')
                    WHERE p.id=? AND p.status='DRAFT' AND p.prepared_by=?)
                """,Boolean.class,order,actor));
        if (!authorized || !(access.hasRole("PURCHASING") || access.hasRole("SUPER_ADMIN"))) throw WarehouseAccess.missing();
        return jdbc.query("""
                SELECT DISTINCT u.id,u.full_name FROM users u JOIN user_roles ur ON ur.user_id=u.id
                JOIN roles r ON r.id=ur.role_id WHERE u.is_active AND r.name IN ('FINANCE','SUPER_ADMIN') AND u.id<>? ORDER BY u.full_name,u.id
                """,(r,n)->new Reviewer(r.getObject(1,UUID.class),r.getString(2)),actor);
    }

    public Link propose(UUID orderId, Request request) {
        UUID sourceOrder = terms(request.originalLine()).order();
        lockOrders(orderId,List.of(sourceOrder));
        Terms target = terms(request.replacementLine());
        Terms source = terms(request.originalLine());
        access.lockCommercialCapability("PURCHASING");
        if (!orderId.equals(target.order()) || orderId.equals(source.order()) || !target.status().equals("DRAFT")
                || !access.actor().equals(target.preparedBy()) || !target.product().equals(source.product())) {
            throw new ConflictException("Select a matching source line and a line on your own draft replacement order");
        }
        if (!financeEligible(request.financeReviewer()) || request.financeReviewer().equals(access.actor())) {
            throw new ConflictException("Select a different active Finance reviewer");
        }
        if (request.arrangement()==Arrangement.FREE && (!target.supplier().equals(source.supplier())
                || request.rejectedReceiptLine()==null || "CANCELLED".equals(source.status()) || target.cost().signum()!=0)) {
            throw new ConflictException("A free replacement requires zero commercial price and an evidenced rejection for the same supplier");
        }
        var existing=jdbc.queryForList("""
                SELECT original_line_id=? AND rejected_receipt_item_id IS NOT DISTINCT FROM CAST(? AS uuid)
                    AND arrangement=? AND requester_id=? AND finance_reviewer_id=? AND commercial_evidence=?
                FROM procurement_replacement_links WHERE replacement_line_id=?
                """,Boolean.class,request.originalLine(),request.rejectedReceiptLine(),request.arrangement().name(),
                access.actor(),request.financeReviewer(),request.commercialEvidence().strip(),request.replacementLine());
        if (!existing.isEmpty()) {
            if (existing.get(0)) return review(request.replacementLine()).link();
            throw new ConflictException("This replacement line was already linked with different evidence");
        }
        validateSource(source,request.originalLine(),request.rejectedReceiptLine(),request.replacementLine(),target.quantity());
        int inserted = jdbc.update("""
                INSERT INTO procurement_replacement_links(replacement_line_id,original_line_id,rejected_receipt_item_id,
                    arrangement,quantity,requester_id,commercial_evidence,finance_reviewer_id)
                VALUES (?,?,?,?,?,?,?,?) ON CONFLICT DO NOTHING
                """,request.replacementLine(),request.originalLine(),request.rejectedReceiptLine(),request.arrangement().name(),
                target.quantity(),access.actor(),request.commercialEvidence().strip(),request.financeReviewer());
        if (inserted!=1) throw new ConflictException("This draft line already has a replacement commitment link");
        audit.record(access.actor(),"PO_REPLACEMENT_PROPOSED","PURCHASE_ORDER",orderId.toString(),request.replacementLine().toString());
        return review(request.replacementLine()).link();
    }

    public Link verify(UUID line, Evidence evidence) {
        var pending=review(line);
        lockOrders(pending.link().orderId(),List.of(terms(pending.link().originalLine()).order()));
        access.lockCommercialCapability("FINANCE");
        Link link=review(line).link();
        if (!link.financeReviewer().equals(access.actor())) throw WarehouseAccess.missing();
        if (link.financeReviewed()) {
            boolean same=Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT cost_evidence=? AND approved_unit_cost=? FROM procurement_replacement_links WHERE replacement_line_id=?
                    """,Boolean.class,evidence.costEvidence().strip(),evidence.valuationUnitCost(),line));
            if (same) return link;
            throw new ConflictException("This replacement line was already verified with different evidence");
        }
        if (!terms(line).status().equals("DRAFT")) {
            throw new ConflictException("Finance evidence may only be verified once on the nominated draft");
        }
        if (link.arrangement()==Arrangement.PAID && evidence.valuationUnitCost().compareTo(terms(line).cost())!=0) {
            throw new ConflictException("Paid replacement valuation must match the approved acquisition price");
        }
        jdbc.update("""
                UPDATE procurement_replacement_links SET cost_evidence=?,approved_unit_cost=?,finance_reviewed_at=clock_timestamp()
                WHERE replacement_line_id=?
                """,evidence.costEvidence().strip(),evidence.valuationUnitCost(),line);
        audit.record(access.actor(),"PO_REPLACEMENT_FINANCE_VERIFIED","PURCHASE_ORDER",link.orderId().toString(),line.toString());
        return review(line).link();
    }

    @Transactional(readOnly=true)
    public List<Link> financeQueue() {
        UUID actor=access.actor();
        if (!(access.hasRole("FINANCE") || access.hasRole("SUPER_ADMIN")) || !financeEligible(actor)) throw WarehouseAccess.missing();
        return jdbc.queryForList("SELECT replacement_line_id FROM procurement_replacement_links WHERE finance_reviewer_id=?",
                UUID.class,actor).stream().map(line -> review(line).link()).toList();
    }

    public void lockForApproval(UUID order) {
        var sources=jdbc.queryForList("""
                SELECT DISTINCT source.purchase_order_id FROM procurement_replacement_links l
                JOIN purchase_order_items target ON target.id=l.replacement_line_id
                JOIN purchase_order_items source ON source.id=l.original_line_id WHERE target.purchase_order_id=?
                """,UUID.class,order);
        lockOrders(order,sources);
    }

    public boolean hasLinks(UUID order) { return !lines(order).isEmpty(); }

    public void requireReady(UUID order, boolean approving) {
        for (UUID line : lines(order)) {
            Review review=review(line);
            Link link=review.link();
            Terms source=terms(link.originalLine());
            Terms target=terms(line);
            jdbc.queryForList("SELECT id FROM users WHERE id=? FOR SHARE",UUID.class,link.financeReviewer());
            if (!link.financeReviewed() || !financeEligible(link.financeReviewer())
                    || (approving && (access.actor().equals(link.financeReviewer()) || access.actor().equals(review.requester())))) {
                throw new ConflictException("Independent current Finance review and a separate Manager are required for this replacement");
            }
            validateSource(source,link.originalLine(),link.rejectedReceiptLine(),line,target.quantity());
        }
    }

    private void validateSource(Terms source,UUID original,UUID rejected,UUID target,BigDecimal requested) {
        BigDecimal eligible;
        if (rejected==null) {
            if (!source.status().equals("CANCELLED")) throw new ConflictException("An original rejection or cancelled line is required");
            eligible=source.quantity().subtract(jdbc.queryForObject("""
                    SELECT coalesce(sum(gross_physical),0) FROM procurement_line_receipt_totals WHERE line_id=?
                    """,BigDecimal.class,original));
        } else {
            eligible=jdbc.queryForList("""
                    SELECT i.received_quantity-i.accepted_quantity-coalesce((SELECT sum(rejected_quantity)
                     FROM receipt_compensations c WHERE c.receipt_item_id=i.id),0)
                    FROM goods_receipt_items i JOIN goods_receipts g ON g.id=i.goods_receipt_id
                    WHERE i.id=? AND i.purchase_order_item_id=? AND g.status='POSTED' AND g.receiving_plan_id IS NOT NULL
                    """,BigDecimal.class,rejected,original).stream().findFirst().orElse(BigDecimal.ZERO);
        }
        BigDecimal committed=committed(original,rejected,target);
        if (requested.add(committed).compareTo(eligible)>0) {
            throw new ConflictException("The requested replacement exceeds the eligible uncommitted quantity");
        }
    }

    public BigDecimal committedForRejection(UUID receiptLine) {
        UUID original=jdbc.queryForObject("SELECT purchase_order_item_id FROM goods_receipt_items WHERE id=?",UUID.class,receiptLine);
        return committed(original,receiptLine,null);
    }

    private BigDecimal committed(UUID original, UUID rejected, UUID excluded) {
        // A terminal replacement retains its actual physical outcomes. Rejected replacement
        // goods can be linked onward without reusing the same capacity on the original line.
        return jdbc.queryForObject("""
                SELECT coalesce(sum(CASE WHEN p.status IN ('CLOSED','RECEIVED') THEN coalesce((
                    SELECT sum(gross_physical-compensated_accepted-compensated_rejected)
                    FROM procurement_line_receipt_totals WHERE line_id=l.replacement_line_id),0)
                    ELSE l.quantity END),0)
                FROM procurement_replacement_links l JOIN purchase_order_items i ON i.id=l.replacement_line_id
                JOIN purchase_orders p ON p.id=i.purchase_order_id
                WHERE l.original_line_id=? AND l.rejected_receipt_item_id IS NOT DISTINCT FROM CAST(? AS uuid)
                  AND l.replacement_line_id IS DISTINCT FROM CAST(? AS uuid) AND p.status NOT IN ('DRAFT','CANCELLED')
                """,BigDecimal.class,original,rejected,excluded);
    }

    private List<UUID> lines(UUID order) {
        return jdbc.queryForList("""
                SELECT l.replacement_line_id FROM procurement_replacement_links l JOIN purchase_order_items i
                ON i.id=l.replacement_line_id WHERE i.purchase_order_id=? ORDER BY l.replacement_line_id
                """,UUID.class,order);
    }

    private boolean financeEligible(UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
                               WHERE u.id=? AND u.is_active AND r.name IN ('FINANCE','SUPER_ADMIN'))
                """,Boolean.class,id));
    }

    private void lockOrders(UUID order,List<UUID> others) {
        var ids=new TreeSet<>(others);
        ids.add(order);
        ids.forEach(id->orders.findDetailedByIdForUpdate(id).orElseThrow(WarehouseAccess::missing));
    }

    private Terms terms(UUID line) {
        return jdbc.query("""
                SELECT p.id,p.supplier_id,i.product_id,p.status,i.quantity,i.unit_cost,p.prepared_by
                FROM purchase_order_items i JOIN purchase_orders p ON p.id=i.purchase_order_id WHERE i.id=?
                """,(r,n)->new Terms(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getObject(3,UUID.class),
                r.getString(4),r.getBigDecimal(5),r.getBigDecimal(6),r.getObject(7,UUID.class)),line)
                .stream().findFirst().orElseThrow(WarehouseAccess::missing);
    }

    private Review review(UUID line) {
        return jdbc.query("""
                SELECT i.purchase_order_id,i.unit_cost,l.* FROM procurement_replacement_links l
                JOIN purchase_order_items i ON i.id=l.replacement_line_id WHERE l.replacement_line_id=?
                """,(r,n)->new Review(new Link(r.getObject("purchase_order_id",UUID.class),line,r.getObject("original_line_id",UUID.class),
                r.getObject("rejected_receipt_item_id",UUID.class),Arrangement.valueOf(r.getString("arrangement")),r.getBigDecimal("quantity"),
                r.getObject("finance_reviewer_id",UUID.class),r.getObject("finance_reviewed_at")!=null,r.getString("commercial_evidence"),
                r.getBigDecimal("unit_cost"),r.getString("cost_evidence")),r.getObject("requester_id",UUID.class)),line)
                .stream().findFirst().orElseThrow(WarehouseAccess::missing);
    }
}
