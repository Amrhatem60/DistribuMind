package com.distribumind.modules.procurement.application.service.receiving;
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
 private final CurrentUserFacade user;
 public GoodsReceiptService(com.distribumind.modules.procurement.application.service.ReceivingPlanService plans, WarehouseAccess access, GoodsReceiptRepository receipts,PurchaseOrderRepository orders,WarehouseService warehouses,
                            InventoryService inventory,AuditService audit,CurrentUserFacade user){
        this.access = access; this.plans = plans;
  this.receipts=receipts;this.orders=orders;this.warehouses=warehouses;this.inventory=inventory;this.audit=audit;this.user=user;
 }
 public GoodsReceiptResponse create(GoodsReceiptRequest request) {
  PurchaseOrder po = orders.findDetailedByIdForUpdate(request.purchaseOrderId())
          .orElseThrow(() -> new NotFoundException("Purchase order not found"));
  access.requireOperation(request.warehouseId(), "WAREHOUSE");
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
   receipt.addItem(new GoodsReceiptItem(poItem, line.receivedQuantity(), line.acceptedQuantity()));
  }
  return response(receipts.save(receipt));
 }
 public GoodsReceiptResponse post(UUID id){
  GoodsReceipt receipt=receipts.findByIdForUpdate(id).orElseThrow(()->WarehouseAccess.missing());
  PurchaseOrder po=orders.findDetailedByIdForUpdate(receipt.getPurchaseOrder().getId())
          .orElseThrow(()->new NotFoundException("Purchase order not found"));
  access.requireOperation(receipt.getWarehouseId(), "WAREHOUSE");
  if(receipt.getStatus()!=GoodsReceiptStatus.DRAFT)throw new ConflictException("Only draft goods receipts can be posted");
  UUID plan = plans.activeForSite(po.getId(),receipt.getWarehouseId());
  if (receipt.getReceivingPlanId()!=null && !plan.equals(receipt.getReceivingPlanId())) {
   throw new ConflictException("The receiving allocation changed. Create a new receipt against the approved plan.");
  }
  receipt.bindPlan(plan);
  requireReceivable(po);
  for(GoodsReceiptItem line:receipt.getItems()){
   PurchaseOrderItem poItem = line.getPurchaseOrderItem();
   validateQuantities(poItem, line.getReceivedQuantity(), line.getAcceptedQuantity());
   plans.requireRemaining(plan,poItem.getId(),receipt.getWarehouseId(),line.getReceivedQuantity());
   requireRemainingQuantity(poItem, line.getReceivedQuantity());
  }
  List<InventoryService.ReceiptStockLine> lines = receipt.getItems().stream()
          .filter(item -> item.getAcceptedQuantity().signum() > 0)
          .map(item -> new InventoryService.ReceiptStockLine(item.getPurchaseOrderItem().getProduct().getId(),
                  item.getAcceptedQuantity(), item.getPurchaseOrderItem().getUnitCost()))
          .sorted(Comparator.comparing(InventoryService.ReceiptStockLine::productId))
          .toList();
  inventory.recordGoodsReceipt(receipt.getId(),receipt.getWarehouseId(),lines);
  receipt.setStatus(GoodsReceiptStatus.POSTED);
  boolean fullyReceived = po.getItems().stream().allMatch(item ->
          receipts.sumReceivedForOrderItem(item.getId()).compareTo(item.getQuantity()) >= 0);
  po.setStatus(fullyReceived ? PurchaseOrderStatus.RECEIVED : PurchaseOrderStatus.PARTIALLY_RECEIVED);
  audit.record(user.currentUserId().orElse(null),"GOODS_RECEIPT_POSTED","GOODS_RECEIPT",
          id.toString(),"Posted " + receipt.getReceiptNumber() + " against " + po.getPoNumber());
  return response(receipt);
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
  BigDecimal remaining = item.getQuantity().subtract(receipts.sumReceivedForOrderItem(item.getId()));
  if (received.compareTo(remaining) > 0) {
   throw new ConflictException("Received quantity exceeds remaining quantity for SKU " + item.getProduct().getSku());
  }
 }
 @Transactional(readOnly=true) public GoodsReceiptResponse get(UUID id){var receipt = find(id); if (!access.hasRole("MANAGER") && !access.assignedSites().contains(receipt.getWarehouseId())) throw WarehouseAccess.missing(); return response(receipt);}
 @Transactional(readOnly=true) public org.springframework.data.domain.Page<GoodsReceiptResponse> list(org.springframework.data.domain.Pageable pageable){var rows = access.hasRole("MANAGER") ? receipts.findAll(pageable) : receipts.findByWarehouseIdIn(access.assignedSites(), pageable); return rows.map(this::response);}
 private GoodsReceipt find(UUID id){return receipts.findDetailedById(id).orElseThrow(()->WarehouseAccess.missing());}
 private GoodsReceiptResponse response(GoodsReceipt r){List<ReceiptLineResponse> lines=r.getItems().stream().map(i->{var p=i.getPurchaseOrderItem();boolean global=access.hasRole("MANAGER");BigDecimal posted=global ? receipts.sumReceivedForOrderItem(p.getId()) : receipts.receivedAtSite(p.getId(),r.getWarehouseId());BigDecimal previous=r.getStatus()==GoodsReceiptStatus.POSTED?posted.subtract(i.getReceivedQuantity()).max(BigDecimal.ZERO):posted;BigDecimal ordered=global ? p.getQuantity() : plans.siteEntitlement(r.getPurchaseOrder().getId(),p.getId(),r.getWarehouseId(),posted); BigDecimal remaining=ordered.subtract(previous).subtract(i.getReceivedQuantity()).max(BigDecimal.ZERO);return new ReceiptLineResponse(i.getId(),p.getId(),p.getProduct().getId(),p.getProduct().getName(),p.getProduct().getSku(),ordered,previous,i.getReceivedQuantity(),remaining,i.getAcceptedQuantity());}).toList();return new GoodsReceiptResponse(r.getId(),r.getReceiptNumber(),r.getPurchaseOrder().getId(),r.getPurchaseOrder().getPoNumber(),r.getReceivedDate(),r.getWarehouseId(),r.getNotes(),r.getStatus().name(),lines,r.getCreatedAt());}
 private String generateNumber(){String n="GR-"+DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS").format(LocalDateTime.now());if(receipts.existsByReceiptNumber(n))throw new ConflictException("Could not generate unique goods receipt number; retry");return n;}
 private String clean(String s){return s==null||s.isBlank()?null:s.trim();}
}
