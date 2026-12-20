package com.distribumind.modules.procurement.application.service.receiving;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.inventory.api.RetryInventoryTransaction;
import com.distribumind.modules.inventory.application.service.InventoryService;
import com.distribumind.modules.procurement.domain.model.receiving.GoodsReceiptStatus;
import com.distribumind.modules.procurement.application.service.ReplacementCommitments;
import com.distribumind.modules.procurement.infrastructure.persistence.repository.PurchaseOrderRepository;
import com.distribumind.modules.procurement.infrastructure.persistence.repository.receiving.GoodsReceiptRepository;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.distribumind.shared.exception.ConflictException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReceiptCorrectionService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final GoodsReceiptRepository receipts;
    private final PurchaseOrderRepository orders;
    private final WarehouseAccess access;
    private final InventoryService inventory;
    private final AuditService audit;
    private final ReplacementCommitments replacements;

    public ReceiptCorrectionService(JdbcTemplate jdbc, ObjectMapper json, GoodsReceiptRepository receipts,
                                    PurchaseOrderRepository orders, WarehouseAccess access,
                                    InventoryService inventory, AuditService audit, ReplacementCommitments replacements) {
        this.jdbc = jdbc;
        this.json = json;
        this.receipts = receipts;
        this.orders = orders;
        this.access = access;
        this.inventory = inventory;
        this.audit = audit;
        this.replacements = replacements;
    }

    public enum Action { VERIFY_SITE, REVIEW_FINANCE, POST, RESUBMIT, REJECT, ESCALATE }
    public enum Obligation { CLEAR, MATCHED, DISPUTED, UNKNOWN }

    public record Request(@NotNull UUID operationKey, @NotNull UUID receiptItemId,
            @NotNull UUID financeReviewerId, @NotNull @PositiveOrZero @Digits(integer=13,fraction=3) BigDecimal accepted,
            @NotNull @PositiveOrZero @Digits(integer=13,fraction=3) BigDecimal rejected,
            @NotBlank @Size(max=500) String reason, @NotBlank @Size(max=240) String sourceReference) {}

    public record FinanceScope(UUID supplierId, UUID purchaseOrderId, UUID receiptItemId, UUID warehouseId,
                               LocalDate receivedDate, BigDecimal accepted, BigDecimal rejected, String currency) {
        boolean matches(FinanceScope expected) {
            return expected.supplierId.equals(supplierId) && expected.purchaseOrderId.equals(purchaseOrderId)
                    && expected.receiptItemId.equals(receiptItemId) && expected.warehouseId.equals(warehouseId)
                    && expected.receivedDate.equals(receivedDate) && "EGP".equals(currency)
                    && accepted!=null && accepted.compareTo(expected.accepted)==0
                    && rejected!=null && rejected.compareTo(expected.rejected)==0;
        }
    }

    public record FinanceEvidence(FinanceScope scope, @NotNull Obligation obligation, @Size(max=240) String supplierReference,
            @Size(max=240) String periodReference, boolean sourcePeriodEligible,
            Instant periodStart, Instant periodEnd, Instant expiresAt, boolean valueApproved) {}

    public record Command(@NotNull UUID operationKey, @Min(1) int expectedRevision, @NotNull Action action,
                          @Size(max=500) String note, @Valid FinanceEvidence financeEvidence) {}

    public record History(int revision, String action, String state, UUID actor, Instant recordedAt, String note) {}
    public record View(UUID id, UUID receiptId, String receiptNumber, UUID receiptItemId, UUID warehouseId,
            String product, int revision, String state, BigDecimal grossPhysical, BigDecimal grossAccepted,
            BigDecimal approvedAcceptedCorrection, BigDecimal approvedRejectedCorrection, String reason,
            String sourceReference, String holdReason, UUID requester, UUID financeReviewer,
            List<Action> actions, List<History> history, FinanceScope expectedFinanceScope, FinanceEvidence financeEvidence) {}
    public record FinanceReviewer(UUID id, String name) {}
    public record Disposition(@NotNull UUID operationKey, @NotNull @Positive @Digits(integer=13,fraction=3) BigDecimal quantity,
                              @NotBlank @Size(max=500) String evidence) {}
    public record Custody(UUID receiptItemId, String product, BigDecimal recorded, BigDecimal remaining,
                          String location, UUID custodian, boolean verified, boolean canConfirmHandover) {}
    private record Line(UUID receipt, String number, UUID item, UUID site, UUID product, String name, UUID plan,
                        UUID purchaseOrder, UUID supplier, LocalDate receivedDate,
                        BigDecimal physical, BigDecimal accepted, boolean fractional, UUID currentUnit, UUID receivedUnit) {}
    private record Case(UUID id, Line line, UUID requester, UUID assignment, UUID finance, UUID sourceUnit, int revision, String state,
                        BigDecimal accepted, BigDecimal rejected, String reason, String reference,
                        UUID primary, UUID primaryAssignment, String hold) {}
    private record Totals(BigDecimal accepted, BigDecimal rejected) {}
    private record Decision(String state, String hold) {}

    private static final String LINE = """
            SELECT g.id AS receipt_id,g.receipt_number,g.warehouse_id,g.receiving_plan_id,i.id AS item_id,
                   g.purchase_order_id,g.received_date,po.supplier_id,
                   p.id AS product_id,p.name AS product_name,i.received_quantity,i.accepted_quantity,u.allows_decimal,p.unit_id,i.received_unit_id
            FROM goods_receipts g JOIN goods_receipt_items i ON i.goods_receipt_id=g.id
            JOIN purchase_orders po ON po.id=g.purchase_order_id
            JOIN purchase_order_items pi ON pi.id=i.purchase_order_item_id
            JOIN products p ON p.id=pi.product_id JOIN units u ON u.id=p.unit_id
            WHERE g.status='POSTED' AND g.id=? AND i.id=?
            """;
    private static final String LIVE_ROLE = """
            SELECT EXISTS(SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id=u.id
                JOIN roles r ON r.id=ur.role_id WHERE u.id=? AND u.is_active AND (r.name=? OR (r.name='SUPER_ADMIN' AND ? IN ('WAREHOUSE','FINANCE'))))
            """;

    @RetryInventoryTransaction
    public View submit(UUID receiptId, Request request) {
        lockReceiptAndOrder(receiptId);
        Line line = line(receiptId, request.receiptItemId());
        UUID actor = access.actor();
        lockAccounts(actor, request.financeReviewerId());
        access.requireOperation(line.site(), "WAREHOUSE");
        if (request.financeReviewerId().equals(actor) || !liveRole(request.financeReviewerId(), "FINANCE")) {
            throw new ConflictException("Select a different active Finance reviewer");
        }
        UUID id = request.operationKey();
        if (replayed(id, id, actor, request)) return view(find(id, false));
        validateQuantities(line, request.accepted(), request.rejected());
        int created = jdbc.update("""
                INSERT INTO receipt_corrections(id,receipt_item_id,requester_id,requester_assignment_id,finance_reviewer_id,source_unit_id,
                    revision,state,accepted_delta,rejected_delta,reason,source_reference)
                VALUES (?,?,?,?,?,?,1,'SUBMITTED',?,?,?,?) ON CONFLICT DO NOTHING
                """, id, line.item(), actor, access.assignmentId(line.site(), false), request.financeReviewerId(),line.currentUnit(),
                request.accepted(), request.rejected(), request.reason().strip(), request.sourceReference().strip());
        if (created!=1) throw new ConflictException("Operation key already in use");
        event(id, id, 1, "SUBMIT", "SUBMITTED", actor, request);
        return view(find(id, false));
    }

    @RetryInventoryTransaction
    public View command(UUID receiptId, UUID id, Command command) {
        lockReceiptAndOrder(receiptId);
        Case current = find(id, true);
        if (!current.line().receipt().equals(receiptId)) throw WarehouseAccess.missing();
        UUID actor = access.actor();
        lockAccounts(actor, current.requester(), current.primary(), current.finance());
        authorize(current, command.action());
        if (replayed(command.operationKey(), id, actor, command)) return view(current);
        if (current.revision() != command.expectedRevision() || !actions(current).contains(command.action())) {
            throw new ConflictException("Refresh the case before taking this action");
        }
        if (command.action() != Action.REVIEW_FINANCE && command.financeEvidence() != null) {
            throw new ConflictException("Finance evidence belongs to an independent Finance review");
        }
        Decision decision = switch (command.action()) {
            case VERIFY_SITE -> verifySite(current, actor, command.note());
            case REVIEW_FINANCE -> reviewFinance(current, command.financeEvidence());
            case POST -> post(current);
            case RESUBMIT -> resubmit(current, command.note());
            case REJECT -> conclude(command.note(), "REJECTED");
            case ESCALATE -> conclude(command.note(), "ESCALATED");
        };
        int revision = current.revision() + (command.action() == Action.RESUBMIT ? 1 : 0);
        jdbc.update("UPDATE receipt_corrections SET revision=?,state=?,hold_reason=? WHERE id=?",
                revision, decision.state(), decision.hold(), id);
        event(command.operationKey(), id, revision, command.action().name(), decision.state(), actor, command);
        return view(find(id, false));
    }

    @Transactional(readOnly=true)
    public List<FinanceReviewer> financeReviewers(UUID receiptId) {
        UUID actor = access.actor();
        UUID site = jdbc.queryForList("SELECT warehouse_id FROM goods_receipts WHERE id=? AND status='POSTED'",
                UUID.class, receiptId).stream().findFirst().orElseThrow(WarehouseAccess::missing);
        if (!access.canOperate(site, false) || !liveRole(actor, "WAREHOUSE")) throw WarehouseAccess.missing();
        return jdbc.query("""
                SELECT DISTINCT u.id,u.full_name FROM users u JOIN user_roles ur ON ur.user_id=u.id
                JOIN roles r ON r.id=ur.role_id WHERE u.is_active AND r.name IN ('FINANCE','SUPER_ADMIN') AND u.id<>? ORDER BY u.full_name,u.id
                """, (rs,row) -> new FinanceReviewer(uuid(rs,"id"),rs.getString("full_name")), actor);
    }

    @Transactional(readOnly=true)
    public List<View> list(UUID receiptId) {
        UUID site = jdbc.queryForList("SELECT warehouse_id FROM goods_receipts WHERE id=? AND status='POSTED'",
                UUID.class,receiptId).stream().findFirst().orElseThrow(WarehouseAccess::missing);
        if (!access.canOperate(site, false) || !liveRole(access.actor(),"WAREHOUSE")) throw WarehouseAccess.missing();
        return jdbc.queryForList("""
                SELECT c.id FROM receipt_corrections c JOIN goods_receipt_items i ON i.id=c.receipt_item_id
                WHERE i.goods_receipt_id=? ORDER BY c.id
                """, UUID.class,receiptId).stream().map(id -> view(find(id,false))).toList();
    }

    @Transactional(readOnly=true)
    public List<View> financeQueue() {
        UUID actor = access.actor();
        if (!(access.hasRole("FINANCE") || access.hasRole("SUPER_ADMIN")) || !liveRole(actor,"FINANCE")) throw WarehouseAccess.missing();
        return jdbc.queryForList("SELECT id FROM receipt_corrections WHERE finance_reviewer_id=? ORDER BY id",
                UUID.class,actor).stream().map(id -> view(find(id,false))).toList();
    }

    private void authorize(Case current, Action action) {
        if (action == Action.REVIEW_FINANCE || action == Action.ESCALATE ||
                (action == Action.REJECT && current.finance().equals(access.actor()))) {
            access.lockCommercialCapability("FINANCE");
            if (!current.finance().equals(access.actor())) throw WarehouseAccess.missing();
            access.requireCommercialSite(current.line().site());
        } else if (action == Action.VERIFY_SITE || action == Action.REJECT) {
            access.requirePrimary(current.line().site());
            if (List.of(current.requester(),current.finance()).contains(access.actor())) throw WarehouseAccess.missing();
        } else {
            access.requireOperation(current.line().site(),"WAREHOUSE");
            if (action == Action.RESUBMIT && !current.requester().equals(access.actor())) throw WarehouseAccess.missing();
        }
    }

    private List<Action> actions(Case c) {
        if (List.of("POSTED","REJECTED").contains(c.state())) return List.of();
        UUID actor = access.actor();
        boolean finance = actor.equals(c.finance()) && (access.hasRole("FINANCE") || access.hasRole("SUPER_ADMIN")) && liveRole(actor,"FINANCE");
        if (finance) return switch (c.state()) {
            case "SITE_VERIFIED", "FINANCE_HOLD" -> List.of(Action.REVIEW_FINANCE,Action.ESCALATE,Action.REJECT);
            case "APPROVED", "ESCALATED" -> List.of(Action.ESCALATE,Action.REJECT);
            default -> List.of();
        };
        boolean warehouse = access.canOperate(c.line().site(), false) && liveRole(actor,"WAREHOUSE");
        if (!warehouse) return List.of();
        if (c.state().equals("APPROVED")) return List.of(Action.POST);
        if (actor.equals(c.requester())) return List.of(Action.RESUBMIT);
        if (access.canOperate(c.line().site(), true) && !actor.equals(c.finance())) {
            return c.state().equals("SUBMITTED") ? List.of(Action.VERIFY_SITE,Action.REJECT) : List.of(Action.REJECT);
        }
        return List.of();
    }

    private Decision verifySite(Case c, UUID actor, String note) {
        requireRequester(c);
        requireNote(note);
        jdbc.update("UPDATE receipt_corrections SET site_reviewer_id=?,site_assignment_id=? WHERE id=?",
                actor, access.assignmentId(c.line().site(),true), c.id());
        return new Decision("SITE_VERIFIED",null);
    }

    private Decision reviewFinance(Case c, FinanceEvidence evidence) {
        requireRequester(c);
        if (!liveAssignment(c.primary(),c.primaryAssignment(),c.line().site(),true)) {
            return hold("SITE_APPROVAL_NO_LONGER_CURRENT");
        }
        String problem = financeProblem(c,evidence, now());
        return problem == null ? new Decision("APPROVED",null) : hold(problem);
    }

    private Decision post(Case c) {
        if (!liveAssignment(c.requester(),c.assignment(),c.line().site(),false)
                || !liveAssignment(c.primary(),c.primaryAssignment(),c.line().site(),true)
                || !liveRole(c.finance(),"FINANCE")) return hold("APPROVAL_NO_LONGER_CURRENT");
        FinanceEvidence evidence = evidence(c);
        String problem = financeProblem(c,evidence,now());
        if (problem != null) return hold(problem);
        Line line = c.line();
        UUID currentUnit=jdbc.queryForObject("SELECT unit_id FROM products WHERE id=? FOR SHARE",UUID.class,line.product());
        if (line.receivedUnit()!=null && !line.receivedUnit().equals(currentUnit)) return hold("RECEIPT_UNIT_CHANGED");
        if (!c.sourceUnit().equals(currentUnit)) return hold("RECEIPT_UNIT_CHANGED");
        if (line.plan() == null) return hold("RECEIVING_PROVENANCE_NOT_VERIFIED");
        Totals totals = compensated(line.item());
        if (totals.accepted().add(c.accepted()).compareTo(line.accepted())>0
                || totals.rejected().add(c.rejected()).compareTo(line.physical().subtract(line.accepted()))>0) {
            return hold("ORIGINAL_QUANTITY_EXHAUSTED");
        }
        if (c.rejected().signum()>0 && (c.rejected().compareTo(custodyRemaining(line.item()))>0
                || c.rejected().add(totals.rejected()).add(replacements.committedForRejection(line.item()))
                    .compareTo(line.physical().subtract(line.accepted()))>0)) {
            return hold("REJECTED_CUSTODY_NOT_AVAILABLE");
        }
        UUID operation = null;
        if (c.accepted().signum()>0) {
            Instant until = evidence.expiresAt().isBefore(evidence.periodEnd()) ? evidence.expiresAt() : evidence.periodEnd();
            var effect = inventory.compensateGoodsReceipt(line.receipt(),line.item(),c.id(),line.site(),line.product(),
                    line.accepted(),c.accepted(),c.reason(),c.requester(),c.finance(),evidence.periodStart(),until);
            if (effect.holdReason()!=null) return hold(effect.holdReason());
            operation = effect.operation();
        }
        jdbc.update("""
                INSERT INTO receipt_compensations(correction_id,revision,receipt_item_id,plan_id,
                   accepted_quantity,rejected_quantity,inventory_operation_id) VALUES (?,?,?,?,?,?,?)
                """, c.id(),c.revision(),line.item(),line.plan(),c.accepted(),c.rejected(),operation);
        return new Decision("POSTED",null);
    }

    private Decision resubmit(Case c, String note) {
        requireRequester(c);
        requireNote(note);
        jdbc.update("UPDATE receipt_corrections SET site_reviewer_id=NULL,site_assignment_id=NULL WHERE id=?",c.id());
        return new Decision("SUBMITTED",null);
    }

    private static Decision conclude(String note, String state) {
        requireNote(note);
        return new Decision(state,null);
    }

    private static void requireNote(String note) {
        if (note == null || note.isBlank()) throw new ConflictException("A reason is required for this action");
    }

    private static Decision hold(String reason) { return new Decision("FINANCE_HOLD",reason); }

    private String financeProblem(Case c, FinanceEvidence e, Instant at) {
        if (e == null || e.obligation() != Obligation.CLEAR || e.supplierReference()==null
                || e.supplierReference().isBlank()) return "SUPPLIER_OBLIGATION_NOT_CLEARED";
        if (e.scope()==null || !e.scope().matches(financeScope(c))) return "FINANCE_EVIDENCE_SCOPE_MISMATCH";
        if (!e.sourcePeriodEligible() || e.periodReference()==null || e.periodReference().isBlank()
                || e.periodStart()==null || e.periodEnd()==null || e.expiresAt()==null
                || at.isBefore(e.periodStart()) || !at.isBefore(e.periodEnd()) || !at.isBefore(e.expiresAt())) {
            return "INELIGIBLE_POSTING_PERIOD_OR_CUTOFF";
        }
        if (c.accepted().signum()>0 && !e.valueApproved()) return "VALUATION_NOT_APPROVED";
        return null;
    }

    private static FinanceScope financeScope(Case c) {
        Line l=c.line();
        return new FinanceScope(l.supplier(),l.purchaseOrder(),l.item(),l.site(),l.receivedDate(),c.accepted(),c.rejected(),"EGP");
    }

    private FinanceEvidence evidence(Case c) {
        return jdbc.queryForList("""
                SELECT (payload->'financeEvidence')::text FROM receipt_correction_events
                WHERE correction_id=? AND revision=? AND action='REVIEW_FINANCE'
                ORDER BY recorded_at DESC,id DESC LIMIT 1
                """,String.class,c.id(),c.revision()).stream().filter(Objects::nonNull).findFirst()
                .map(raw -> decode(raw,FinanceEvidence.class)).orElse(null);
    }

    private void lockReceiptAndOrder(UUID receipt) {
        var source = receipts.findByIdForUpdate(receipt).orElseThrow(WarehouseAccess::missing);
        if (source.getStatus()!=GoodsReceiptStatus.POSTED) throw WarehouseAccess.missing();
        orders.findDetailedByIdForUpdate(source.getPurchaseOrder().getId()).orElseThrow(WarehouseAccess::missing);
    }

    private void lockAccounts(UUID... accounts) {
        var ids = new TreeSet<UUID>();
        for (UUID account : accounts) if (account!=null) ids.add(account);
        ids.forEach(id -> jdbc.queryForList("SELECT id FROM users WHERE id=? FOR SHARE",UUID.class,id));
    }

    private boolean liveRole(UUID actor, String role) {
        return Boolean.TRUE.equals(jdbc.queryForObject(LIVE_ROLE,Boolean.class,actor,role,role));
    }

    private boolean liveAssignment(UUID actor,UUID assignment,UUID site,boolean primary) {
        return actor!=null && Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM warehouse_assignments a JOIN users u ON u.id=a.user_id AND u.is_active
                WHERE a.ends_at IS NULL AND a.starts_at<=clock_timestamp() AND a.id=? AND a.user_id=? AND a.warehouse_id=?
                  AND ((a.kind IN ('PRIMARY_MANAGER','MEMBER') AND (NOT ? OR a.kind='PRIMARY_MANAGER')
                        AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=u.id AND r.name='WAREHOUSE'))
                    OR (a.kind='SUPER_ADMIN_ACCESS'
                        AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=u.id AND r.name='SUPER_ADMIN'))))
                """,Boolean.class,assignment,actor,site,primary));
    }

    private void requireRequester(Case c) {
        if (!liveAssignment(c.requester(),c.assignment(),c.line().site(),false)) {
            throw new ConflictException("The original warehouse assignment is no longer current");
        }
    }

    private Instant now() { return jdbc.queryForObject("SELECT clock_timestamp()",OffsetDateTime.class).toInstant(); }

    private void validateQuantities(Line line,BigDecimal accepted,BigDecimal rejected) {
        if (accepted.add(rejected).signum()<=0 || accepted.compareTo(line.accepted())>0
                || rejected.compareTo(line.physical().subtract(line.accepted()))>0
                || (!line.fractional() && (accepted.stripTrailingZeros().scale()>0 || rejected.stripTrailingZeros().scale()>0))) {
            throw new ConflictException("Correction quantities must be within the original accepted and rejected quantities");
        }
    }

    private Totals compensated(UUID item) {
        return jdbc.queryForObject("""
                SELECT coalesce(sum(accepted_quantity),0),coalesce(sum(rejected_quantity),0)
                FROM receipt_compensations WHERE receipt_item_id=?
                """,(rs,row)->new Totals(rs.getBigDecimal(1),rs.getBigDecimal(2)),item);
    }

    private BigDecimal custodyRemaining(UUID item) {
        return jdbc.queryForList("""
                SELECT quantity-coalesce((SELECT sum(rejected_quantity) FROM receipt_compensations WHERE receipt_item_id=c.receipt_item_id),0)
                    -coalesce((SELECT sum(quantity) FROM receipt_rejection_dispositions WHERE receipt_item_id=c.receipt_item_id),0)
                FROM receipt_rejected_custody c WHERE receipt_item_id=?
                """,BigDecimal.class,item).stream().findFirst().orElse(BigDecimal.ZERO);
    }

    private boolean replayed(UUID key,UUID id,UUID actor,Object request) {
        var known = jdbc.query("""
                SELECT correction_id=? AND actor_id=? AND payload=CAST(? AS jsonb) FROM receipt_correction_events WHERE id=?
                """,(rs,row)->rs.getBoolean(1),id,actor,encode(request),key).stream().findFirst();
        if (known.isPresent() && !known.get()) throw new ConflictException("Operation key already used for different data");
        return known.orElse(false);
    }

    private void event(UUID key, UUID id, int revision, String action,String state,UUID actor,Object payload) {
        int changed = jdbc.update("""
                INSERT INTO receipt_correction_events(id,correction_id,revision,action,state,actor_id,payload)
                VALUES (?,?,?,?,?,?,CAST(? AS jsonb)) ON CONFLICT DO NOTHING
                """,key,id,revision,action,state,actor,encode(payload));
        if (changed!=1) throw new ConflictException("Operation key is already in use");
        audit.record(actor,"RECEIPT_CORRECTION_"+action,"RECEIPT_CORRECTION",id.toString(),state);
    }

    private View view(Case c) {
        Line l=c.line();
        var history=jdbc.query("""
                SELECT revision,action,state,actor_id,recorded_at,CASE WHEN action<>'REVIEW_FINANCE' THEN payload->>'note' END AS note
                FROM receipt_correction_events
                WHERE correction_id=? ORDER BY recorded_at,id
                """,(rs,row)->new History(rs.getInt(1),rs.getString(2),rs.getString(3),uuid(rs,"actor_id"),
                rs.getObject(5,OffsetDateTime.class).toInstant(),rs.getString("note")),c.id());
        boolean finance=access.actor().equals(c.finance()) && (access.hasRole("FINANCE") || access.hasRole("SUPER_ADMIN")) && liveRole(c.finance(),"FINANCE");
        return new View(c.id(),l.receipt(),l.number(),l.item(),l.site(),l.name(),c.revision(),c.state(),l.physical(),l.accepted(),
                c.accepted(),c.rejected(),c.reason(),c.reference(),c.hold(),c.requester(),c.finance(),actions(c),history,
                finance ? financeScope(c) : null,finance ? evidence(c) : null);
    }

    private Case find(UUID id,boolean lock) {
        return jdbc.query("""
                SELECT c.*,i.goods_receipt_id FROM receipt_corrections c JOIN goods_receipt_items i ON i.id=c.receipt_item_id
                WHERE c.id=?
                """+(lock?" FOR UPDATE OF c":""),(rs,row)->new Case(id,line(uuid(rs,"goods_receipt_id"),uuid(rs,"receipt_item_id")),
                uuid(rs,"requester_id"),uuid(rs,"requester_assignment_id"),uuid(rs,"finance_reviewer_id"),uuid(rs,"source_unit_id"),rs.getInt("revision"),
                rs.getString("state"),rs.getBigDecimal("accepted_delta"),rs.getBigDecimal("rejected_delta"),rs.getString("reason"),
                rs.getString("source_reference"),uuid(rs,"site_reviewer_id"),uuid(rs,"site_assignment_id"),rs.getString("hold_reason")),id)
                .stream().findFirst().orElseThrow(WarehouseAccess::missing);
    }

    private Line line(UUID receipt, UUID item) {
        return jdbc.query(LINE,(rs,row)->new Line(receipt,rs.getString("receipt_number"),item,uuid(rs,"warehouse_id"),
                uuid(rs,"product_id"),rs.getString("product_name"),uuid(rs,"receiving_plan_id"),uuid(rs,"purchase_order_id"),
                uuid(rs,"supplier_id"),rs.getObject("received_date",LocalDate.class),rs.getBigDecimal("received_quantity"),
                rs.getBigDecimal("accepted_quantity"),rs.getBoolean("allows_decimal"),uuid(rs,"unit_id"),uuid(rs,"received_unit_id")),receipt,item).stream().findFirst()
                .orElseThrow(WarehouseAccess::missing);
    }

    @Transactional(readOnly=true)
    public List<Custody> custody(UUID receipt) {
        UUID site=jdbc.queryForList("SELECT warehouse_id FROM goods_receipts WHERE id=? AND status='POSTED'",
                UUID.class,receipt).stream().findFirst().orElseThrow(WarehouseAccess::missing);
        UUID actor=access.actor();
        if (!access.canOperate(site,false) || !liveRole(actor,"WAREHOUSE")) throw WarehouseAccess.missing();
        return jdbc.query("""
                SELECT i.id AS receipt_item_id, i.received_quantity-i.accepted_quantity AS gross_rejected,
                       c.quantity,c.location,c.custodian_id
                FROM goods_receipt_items i LEFT JOIN receipt_rejected_custody c ON c.receipt_item_id=i.id
                WHERE i.goods_receipt_id=? AND i.received_quantity>i.accepted_quantity ORDER BY i.id
                """,(r,n)->custodyView(receipt,uuid(r,"receipt_item_id"),r.getBigDecimal("gross_rejected"),r.getString("location"),
                uuid(r,"custodian_id")),receipt);
    }

    @RetryInventoryTransaction
    public Custody confirmRejectedHandover(UUID receipt,UUID item,Disposition request) {
        lockReceiptAndOrder(receipt);
        Line source=line(receipt,item);
        access.requirePrimary(source.site());
        var current=custody(receipt).stream().filter(r->r.receiptItemId().equals(item)).findFirst()
                .orElseThrow(WarehouseAccess::missing);
        if (!current.canConfirmHandover()) throw WarehouseAccess.missing();
        var recorded=jdbc.queryForList("""
                SELECT receipt_item_id=? AND reviewer_id=? AND quantity=? AND evidence=?
                FROM receipt_rejection_dispositions WHERE id=?
                """,Boolean.class,item,access.actor(),request.quantity(),request.evidence().strip(),request.operationKey());
        if (!recorded.isEmpty()) {
            if (recorded.get(0)) return current;
            throw new ConflictException("Operation key already used for different data");
        }
        if (request.quantity().compareTo(current.remaining())>0
                || (!source.fractional() && request.quantity().stripTrailingZeros().scale()>0)) {
            throw new ConflictException("Handover exceeds the recorded rejected custody");
        }
        int created=jdbc.update("""
                INSERT INTO receipt_rejection_dispositions(id,receipt_item_id,quantity,reviewer_id,evidence)
                VALUES (?,?,?,?,?) ON CONFLICT DO NOTHING
                """,request.operationKey(),item,request.quantity(),access.actor(),request.evidence().strip());
        if (created!=1) throw new ConflictException("Operation key already in use");
        audit.record(access.actor(),"REJECTED_RECEIPT_HANDOVER_CONFIRMED","GOODS_RECEIPT",receipt.toString(),item.toString());
        return custodyView(receipt,item,current.recorded(),current.location(),current.custodian());
    }

    private Custody custodyView(UUID receipt,UUID item,BigDecimal quantity,String location,UUID custodian) {
        Line source=line(receipt,item);
        boolean verified=custodian!=null;
        return new Custody(item,source.name(),quantity,verified ? custodyRemaining(item) : quantity,location,custodian,
                verified,verified && !custodian.equals(access.actor()) && access.canOperate(source.site(),true));
    }

    private static UUID uuid(ResultSet rs,String key) throws SQLException { return rs.getObject(key,UUID.class); }
    private String encode(Object value) {
        try { return json.writeValueAsString(value); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Cannot encode correction evidence",e); }
    }
    private <T> T decode(String raw,Class<T> type) {
        try { return json.readValue(raw,type); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Cannot read correction evidence",e); }
    }
}
