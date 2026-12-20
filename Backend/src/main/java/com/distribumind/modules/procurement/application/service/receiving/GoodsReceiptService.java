package com.distribumind.modules.procurement.application.service.receiving;
import com.distribumind.modules.inventory.api.RetryInventoryTransaction;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.shared.exception.ConflictException;import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.modules.procurement.domain.model.*;import com.distribumind.modules.procurement.infrastructure.persistence.repository.PurchaseOrderRepository;
import com.distribumind.modules.procurement.presentation.dto.receiving.GoodsReceiptRequests.*;import com.distribumind.modules.procurement.presentation.dto.receiving.GoodsReceiptResponses.*;import com.distribumind.modules.procurement.domain.model.receiving.*;import com.distribumind.modules.procurement.infrastructure.persistence.repository.receiving.GoodsReceiptRepository;import com.distribumind.modules.warehouses.application.service.WarehouseService;import com.distribumind.modules.inventory.application.service.InventoryService;
import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;import java.math.BigDecimal;import java.time.*;import java.time.format.DateTimeFormatter;import java.util.*;
@Service @Transactional
public class GoodsReceiptService {
    private final WarehouseAccess access;
 private final com.distribumind.modules.procurement.application.service.ReceivingPlanService plans;
 private final GoodsReceiptRepository receipts;private final PurchaseOrderRepository orders;private final WarehouseService warehouses;private final InventoryService inventory;
 private final AuditService audit;
 private final org.springframework.jdbc.core.JdbcTemplate jdbc;
 private final CurrentUserFacade user;
 public GoodsReceiptService(com.distribumind.modules.procurement.application.service.ReceivingPlanService plans, WarehouseAccess access, GoodsReceiptRepository receipts,PurchaseOrderRepository orders,WarehouseService warehouses,
                            InventoryService inventory,AuditService audit,CurrentUserFacade user,org.springframework.jdbc.core.JdbcTemplate jdbc){
        this.access = access; this.plans = plans;
  this.receipts=receipts;this.orders=orders;this.warehouses=warehouses;this.inventory=inventory;this.audit=audit;this.user=user;this.jdbc=jdbc;
 }
 public GoodsReceiptResponse create(GoodsReceiptRequest request) {
  PurchaseOrder po = orders.findDetailedByIdForUpdate(request.purchaseOrderId())
          .orElseThrow(() -> new NotFoundException("Purchase order not found"));
  access.requireCompanyOperation(request.warehouseId(), "WAREHOUSE");
  UUID plan = plans.activeForSite(po.getId(), request.warehouseId());
  requireReceivable(po);
  if (request.receivedDate().isBefore(po.getOrderDate())) {
   throw new ConflictException("Received date cannot be before purchase order date");
  }
  warehouses.requireActive(request.warehouseId());
  GoodsReceipt receipt = new GoodsReceipt(generateNumber(), po, request.receivedDate(),
          request.warehouseId(), clean(request.notes()));
  receipt.bindPlan(plan);
  Set<UUID> seen = new HashSet<>();
  for (ReceiptLineRequest line : request.items()) {
   if (!seen.add(line.purchaseOrderItemId())) {
    throw new ConflictException("Duplicate purchase order item in receipt");
   }
   PurchaseOrderItem poItem = po.getItems().stream()
           .filter(item -> item.getId().equals(line.purchaseOrderItemId()))
           .findFirst().orElseThrow(() -> new ConflictException("Receipt item does not belong to this purchase order"));
   validateQuantities(poItem, line.receivedQuantity(), line.acceptedQuantity());
   plans.requireRemaining(plan, poItem.getId(),request.warehouseId(),line.receivedQuantity());
   requireRemainingQuantity(poItem, line.receivedQuantity());
   var item = new GoodsReceiptItem(poItem, line.receivedQuantity(), line.acceptedQuantity());
   item.recordObservation(poItem.getProduct().getUnit().getId(),clean(line.rejectionLocation()),clean(line.rejectionEvidence()));
   receipt.addItem(item);
  }
  return response(receipts.save(receipt));
 }
    @RetryInventoryTransaction
    public GoodsReceiptResponse post(UUID id){
  GoodsReceipt receipt=receipts.findByIdForUpdate(id).orElseThrow(()->WarehouseAccess.missing());
  PurchaseOrder po=orders.findDetailedByIdForUpdate(receipt.getPurchaseOrder().getId())
          .orElseThrow(()->new NotFoundException("Purchase order not found"));
  access.requireCompanyOperation(receipt.getWarehouseId(), "WAREHOUSE");
  if(receipt.getStatus()!=GoodsReceiptStatus.DRAFT)throw new ConflictException("Only draft goods receipts can be posted");
  UUID plan = plans.activeForSite(po.getId(),receipt.getWarehouseId());
  if (receipt.getReceivingPlanId()!=null && !plan.equals(receipt.getReceivingPlanId())) {
   throw new ConflictException("The receiving allocation changed. Create a new receipt against the approved plan.");
  }
  receipt.bindPlan(plan);
  requireReceivable(po);
  for(GoodsReceiptItem line:receipt.getItems()){
   PurchaseOrderItem poItem = line.getPurchaseOrderItem();
   if (line.getReceivedUnitId()!=null && !line.getReceivedUnitId().equals(poItem.getProduct().getUnit().getId())) {
    throw new ConflictException("The product unit changed. Create a new receipt using the current unit.");
   }
   validateQuantities(poItem, line.getReceivedQuantity(), line.getAcceptedQuantity());
   plans.requireRemaining(plan,poItem.getId(),receipt.getWarehouseId(),line.getReceivedQuantity());
   requireRemainingQuantity(poItem, line.getReceivedQuantity());
  }
  List<InventoryService.ReceiptStockLine> lines = receipt.getItems().stream()
          .filter(item -> item.getAcceptedQuantity().signum() > 0)
          .map(item -> new InventoryService.ReceiptStockLine(item.getId(), item.getPurchaseOrderItem().getProduct().getId(),
                  item.getAcceptedQuantity(), receiptUnitCost(item.getPurchaseOrderItem())))
          .sorted(Comparator.comparing(InventoryService.ReceiptStockLine::productId))
          .toList();
  inventory.recordGoodsReceipt(receipt.getId(),receipt.getWarehouseId(),lines);
  for (GoodsReceiptItem line : receipt.getItems()) {
   BigDecimal rejected = line.getReceivedQuantity().subtract(line.getAcceptedQuantity());
   if (rejected.signum()>0 && line.getRejectionLocation()!=null && line.getRejectionEvidence()!=null) {
    jdbc.update("""
       INSERT INTO receipt_rejected_custody(receipt_item_id,quantity,location,custodian_id,evidence)
       VALUES (?,?,?,?,?)
       """,line.getId(),rejected,line.getRejectionLocation(),access.actor(),line.getRejectionEvidence());
   }
  }
  receipt.setStatus(GoodsReceiptStatus.POSTED);
  receipts.flush();
  boolean fullyReceived = po.getItems().stream().allMatch(item ->
          plans.netPhysical(item.getId()).compareTo(item.getQuantity()) >= 0);
  po.setStatus(fullyReceived ? PurchaseOrderStatus.RECEIVED : PurchaseOrderStatus.PARTIALLY_RECEIVED);
  audit.record(user.currentUserId().orElse(null),"GOODS_RECEIPT_POSTED","GOODS_RECEIPT",
          id.toString(),"Posted " + receipt.getReceiptNumber() + " against " + po.getPoNumber());
  return response(receipt);
 }
 private BigDecimal receiptUnitCost(PurchaseOrderItem item) {
  var linked = jdbc.query("SELECT approved_unit_cost FROM procurement_replacement_links WHERE replacement_line_id=?",
          (rs,row) -> rs.getBigDecimal(1),item.getId());
  if (linked.isEmpty()) return item.getUnitCost();
  if (linked.get(0)==null) throw new ConflictException("Replacement acquisition cost requires independent Finance verification");
  return linked.get(0);
 }
 private void requireReceivable(PurchaseOrder po) {
  if (!po.getStatus().allowsReceiving()) {
   throw new ConflictException("Goods can only be received against an approved or partially received purchase order");
  }
 }
 private void validateQuantities(PurchaseOrderItem item, BigDecimal received, BigDecimal accepted) {
  if (accepted.signum() < 0 || accepted.compareTo(received) > 0) {
   throw new ConflictException("Accepted quantity must be between zero and the received quantity");
  }
  if (!item.getProduct().getUnit().isAllowsDecimal()
          && (received.stripTrailingZeros().scale() > 0 || accepted.stripTrailingZeros().scale() > 0)) {
   throw new ConflictException("A whole quantity is required for SKU " + item.getProduct().getSku());
  }
 }
 private void requireRemainingQuantity(PurchaseOrderItem item, BigDecimal received) {
  BigDecimal remaining = item.getQuantity().subtract(plans.netPhysical(item.getId()));
  if (received.compareTo(remaining) > 0) {
   throw new ConflictException("Received quantity exceeds remaining quantity for SKU " + item.getProduct().getSku());
  }
 }
 @Transactional(readOnly=true) public GoodsReceiptResponse get(UUID id){var receipt = find(id); if (!(access.hasRole("MANAGER") || access.hasRole("SUPER_ADMIN")) && !access.assignedSites().contains(receipt.getWarehouseId())) throw WarehouseAccess.missing(); return response(receipt);}
 @Transactional(readOnly=true) public org.springframework.data.domain.Page<GoodsReceiptResponse> list(org.springframework.data.domain.Pageable pageable){var rows = (access.hasRole("MANAGER") || access.hasRole("SUPER_ADMIN")) ? receipts.findAll(pageable) : receipts.findByWarehouseIdIn(access.assignedSites(), pageable); return rows.map(this::response);}
 private GoodsReceipt find(UUID id){return receipts.findDetailedById(id).orElseThrow(()->WarehouseAccess.missing());}
 private GoodsReceiptResponse response(GoodsReceipt receipt) {
  boolean commercial = (access.hasRole("MANAGER") || access.hasRole("SUPER_ADMIN"));
  var lines = receipt.getItems().stream().map(item -> {
   var line = item.getPurchaseOrderItem();
   var totals = plans.totals(line, commercial, commercial ? null : receipt.getWarehouseId());
   BigDecimal previous = receipt.getStatus() == GoodsReceiptStatus.POSTED
           ? totals.grossPhysical().subtract(item.getReceivedQuantity()) : totals.grossPhysical();
   BigDecimal ordered = commercial ? line.getQuantity() : totals.grossPhysical().add(totals.receivingAuthority());
   BigDecimal remaining = receipt.getStatus() == GoodsReceiptStatus.POSTED ? totals.receivingAuthority()
           : totals.receivingAuthority().subtract(item.getReceivedQuantity()).max(BigDecimal.ZERO);
   return new ReceiptLineResponse(item.getId(),line.getId(),line.getProduct().getId(),line.getProduct().getName(),
           line.getProduct().getSku(),ordered,previous,item.getReceivedQuantity(),remaining,item.getAcceptedQuantity(),totals);
  }).toList();
  return new GoodsReceiptResponse(receipt.getId(),receipt.getReceiptNumber(),receipt.getPurchaseOrder().getId(),
          receipt.getPurchaseOrder().getPoNumber(),receipt.getReceivedDate(),receipt.getWarehouseId(),receipt.getNotes(),
          receipt.getStatus().name(),lines,receipt.getCreatedAt());
 }
 private String generateNumber(){String n="GR-"+DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS").format(LocalDateTime.now());if(receipts.existsByReceiptNumber(n))throw new ConflictException("Could not generate unique goods receipt number; retry");return n;}
 private String clean(String s){return s==null||s.isBlank()?null:s.trim();}
}
