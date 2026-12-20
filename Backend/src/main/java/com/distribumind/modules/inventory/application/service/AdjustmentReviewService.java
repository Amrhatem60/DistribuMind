package com.distribumind.modules.inventory.application.service;

import com.distribumind.modules.inventory.api.RetryInventoryTransaction;
import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.*;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.distribumind.shared.approval.IndependentApproval;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
@Transactional
public class AdjustmentReviewService {
    private final IndependentApproval reviews;
    private final WarehouseAccess access;
    private final InventoryService inventory;
    private final InventoryPosting posting;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public AdjustmentReviewService(IndependentApproval reviews,WarehouseAccess access,InventoryService inventory,
                                   InventoryPosting posting,JdbcTemplate jdbc,ObjectMapper json) {
        this.reviews=reviews;
        this.access=access;
        this.inventory=inventory;
        this.posting=posting;
        this.jdbc=jdbc;
        this.json=json;
    }

    public record Material(AdjustmentRequest request,String balanceVersion) {}
    public record Pending(UUID id,AdjustmentRequest request,boolean canApprove,String status) {}

    public UUID request(AdjustmentRequest request) {
        access.requireOperation(request.warehouseId(),"WAREHOUSE");
        var id=UUID.randomUUID();
        reviews.request("STOCK_ADJUSTMENT",id,"WAREHOUSE",access.assignmentId(request.warehouseId(),false),
                new Material(request,version(request)));
        return id;
    }

    private String version(AdjustmentRequest request) {
        if (jdbc.queryForList("SELECT id FROM products WHERE id=? AND status='ACTIVE'",
                UUID.class,request.productId()).isEmpty()) throw WarehouseAccess.missing();
        return posting.adjustmentVersion(new InventoryPosting.Key(request.warehouseId(), request.productId()));
    }

    private Material decode(String payload) {
        try { return json.readValue(payload,Material.class); }
        catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException("Invalid adjustment request",e);}
    }

    @Transactional(readOnly=true)
    public List<Pending> pending() {
        return jdbc.query("""
                SELECT r.record_id,r.payload::text,r.requester,m.user_id AS manager FROM operation_reviews r
                JOIN warehouse_assignments original ON original.id=r.assignment_id AND original.ends_at IS NULL
                LEFT JOIN current_warehouse_assignments m ON m.warehouse_id=original.warehouse_id AND m.kind='PRIMARY_MANAGER'
                WHERE r.operation='STOCK_ADJUSTMENT' AND r.approved_by IS NULL
                  AND (? OR EXISTS(SELECT 1 FROM current_warehouse_assignments a WHERE a.warehouse_id=original.warehouse_id AND a.user_id=?))
                  AND (? OR r.requester=? OR m.user_id=?) ORDER BY r.requested_at,r.record_id
                """,(rs,n)->{
                    UUID manager=rs.getObject("manager",UUID.class);
                    UUID requester=rs.getObject("requester",UUID.class);
                    boolean eligible=access.hasRole("SUPER_ADMIN") ? !access.actor().equals(requester) : manager!=null && !manager.equals(requester);
                    return new Pending(rs.getObject("record_id",UUID.class),decode(rs.getString("payload")).request(),
                        eligible && (access.hasRole("SUPER_ADMIN") || manager.equals(access.actor())),eligible ? "Awaiting primary manager review" : "Held: independent primary manager required");
                },access.hasRole("SUPER_ADMIN"),access.actor(),access.hasRole("SUPER_ADMIN"),access.actor(),access.actor());
    }
    @RetryInventoryTransaction
    public StockMovementResponse approve(UUID id) {
        var material=jdbc.queryForList("""
                SELECT payload::text FROM operation_reviews WHERE operation='STOCK_ADJUSTMENT' AND record_id=?
                """,String.class,id).stream().findFirst().map(this::decode).orElseThrow(WarehouseAccess::missing);
        var request=material.request();
        if (!access.canOperate(request.warehouseId(), true)) throw WarehouseAccess.missing();
        reviews.lockParticipants("STOCK_ADJUSTMENT", id);
        access.requirePrimary(request.warehouseId());
        reviews.approve("STOCK_ADJUSTMENT",id,"WAREHOUSE",new Material(request,version(request)));
        return inventory.applyReviewedAdjustment(id,reviews.requester("STOCK_ADJUSTMENT", id),request);
    }
}
