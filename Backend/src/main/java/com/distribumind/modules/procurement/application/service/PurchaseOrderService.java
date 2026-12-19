package com.distribumind.modules.procurement.application.service;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import com.distribumind.modules.catalog.domain.model.Product;
import com.distribumind.modules.catalog.infrastructure.persistence.repository.ProductRepository;
import com.distribumind.modules.procurement.presentation.dto.PurchaseOrderRequests.*;
import com.distribumind.modules.procurement.presentation.dto.PurchaseOrderResponses.*;
import com.distribumind.modules.procurement.domain.model.*;
import com.distribumind.modules.procurement.infrastructure.persistence.repository.PurchaseOrderRepository;
import com.distribumind.modules.suppliers.domain.model.Supplier;
import com.distribumind.modules.suppliers.infrastructure.persistence.repository.SupplierRepository;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.UUID;

@Service @Transactional
public class PurchaseOrderService {
    private final WarehouseAccess access;
 private final PurchaseOrderRepository orders; private final SupplierRepository suppliers; private final ProductRepository products;
 private final com.distribumind.shared.approval.IndependentApproval reviews;
 private final ReceivingPlanService plans;
 private final ReplacementCommitments replacements;
 private final AuditService audit;
 private final CurrentUserFacade currentUser;
 public PurchaseOrderService(WarehouseAccess access, PurchaseOrderRepository orders, SupplierRepository suppliers, ProductRepository products,
                             AuditService audit, CurrentUserFacade currentUser, com.distribumind.shared.approval.IndependentApproval reviews, ReceivingPlanService plans, ReplacementCommitments replacements) {
  this.reviews=reviews; this.plans=plans; this.replacements=replacements;
        this.access = access;
  this.orders = orders;
  this.suppliers = suppliers;
  this.products = products;
  this.audit = audit;
  this.currentUser = currentUser;
 }
 public PurchaseOrderResponse create(PurchaseOrderRequest r){validateDates(r.orderDate(),r.expectedDeliveryDate()); Supplier s=activeSupplier(r.supplierId()); PurchaseOrder po=new PurchaseOrder(generateNumber(),s,r.orderDate(),r.expectedDeliveryDate(),clean(r.notes())); po.preparedBy(access.actor());addItems(po,r.items()); return response(orders.saveAndFlush(po));}
 public PurchaseOrderResponse update(UUID id,PurchaseOrderRequest r){PurchaseOrder po=lock(id);ensureDraft(po);if(replacements.hasLinks(id))throw new ConflictException("Create a new draft to change linked replacement terms");validateDates(r.orderDate(),r.expectedDeliveryDate());po.update(activeSupplier(r.supplierId()),r.orderDate(),r.expectedDeliveryDate(),clean(r.notes()));po.preparedBy(access.actor());addItems(po,r.items());orders.flush();return response(po);}
 @Transactional(readOnly=true) public Page<PurchaseOrderResponse> list(Pageable pageable){return (procurementOversight() ? orders.findAll(pageable) : orders.findForWorker(access.actor(),PageRequest.of(pageable.getPageNumber(),pageable.getPageSize()))).map(this::response);}

 @Transactional(readOnly=true)
 public Page<PurchaseOrderResponse> listOpen(Pageable pageable) {
    return orders.findOpen(procurementOversight(), access.actor(),
            PageRequest.of(pageable.getPageNumber(), pageable.getPageSize())).map(this::response);
 }
 @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN','MANAGER','PURCHASING','WAREHOUSE','FINANCE','SUPER_ADMIN')")
 public long dashboardOpenCount(UUID site) { return orders.countOpen(procurementOversight(),access.actor(),site); }
 @Transactional(readOnly=true) public PurchaseOrderResponse get(UUID id){if (!procurementOversight() && !orders.workerCanRead(id,access.actor())) throw WarehouseAccess.missing(); return response(find(id));}
 public PurchaseOrderResponse submit(UUID id){replacements.lockForApproval(id);PurchaseOrder po=lock(id);replacements.requireReady(id,false);requireStatus(po,PurchaseOrderStatus.DRAFT,"Only draft purchase orders can be submitted");reviews.request("PO_APPROVAL",id,"PURCHASING",null,java.util.List.of(commercialTerms(po),plans.pending(id)));po.setStatus(PurchaseOrderStatus.SUBMITTED);return response(po);}
 public PurchaseOrderResponse approve(UUID id) {
  replacements.lockForApproval(id);
  PurchaseOrder po = lock(id);
  requireStatus(po, PurchaseOrderStatus.SUBMITTED, "Only submitted purchase orders can be approved");
  if (access.actor().equals(po.getPreparedBy())) throw new ConflictException("A different manager must approve this order");
  replacements.requireReady(id,true);
  UUID plan = plans.pending(id);
  reviews.lockParticipants("PO_APPROVAL", id, reviews.requester("RECEIVING_PLAN", plan));
  reviews.approve("PO_APPROVAL",id,"MANAGER",java.util.List.of(commercialTerms(po),plan));
  plans.activate(po,plan);
  po.setStatus(PurchaseOrderStatus.APPROVED);
  recordTransition(po);
  return response(po);
 }
 public PurchaseOrderResponse cancel(UUID id, boolean manager) {
  PurchaseOrder po = lock(id);
  PurchaseOrderStatus status = po.getStatus();
  if (status.allowsReceiving() && plans.hasCompensation(id)) {
   throw new ConflictException("Close the corrected order through independent receiving reconciliation");
  }
  if (status == PurchaseOrderStatus.DRAFT || status == PurchaseOrderStatus.SUBMITTED
          || (manager && status == PurchaseOrderStatus.APPROVED)) {
   po.setStatus(PurchaseOrderStatus.CANCELLED);
  } else if (manager && status == PurchaseOrderStatus.PARTIALLY_RECEIVED) {
   po.setStatus(PurchaseOrderStatus.CLOSED);
  } else {
   throw new ConflictException("This purchase order cannot be cancelled or closed in its current state");
  }
  recordTransition(po);
  return response(po);
 }
 private Object commercialTerms(PurchaseOrder po) {
  return java.util.Arrays.asList(po.getSupplier().getId(),po.getOrderDate(),po.getExpectedDeliveryDate(),po.getNotes(),
      po.getItems().stream().sorted(java.util.Comparator.comparing(PurchaseOrderItem::getId))
        .map(i -> java.util.List.of(i.getId(),i.getProduct().getId(),i.getQuantity(),i.getUnitCost())).toList());
 }

 private boolean procurementOversight() {
  return access.oversight() || access.hasRole("PURCHASING");
 }

 private void recordTransition(PurchaseOrder po) {
  audit.record(currentUser.currentUserId().orElse(null), "PURCHASE_ORDER_" + po.getStatus().name(),
          "PURCHASE_ORDER", po.getId().toString(), "Purchase order " + po.getPoNumber() + " changed status");
 }
 private void addItems(PurchaseOrder po, java.util.List<ItemRequest> rows) {
  java.util.Set<UUID> seen = new java.util.HashSet<>();
  for (ItemRequest row : rows) {
   if (!seen.add(row.productId())) {
    throw new ConflictException("A product can appear only once in a purchase order");
   }
   Product product = products.findById(row.productId())
           .orElseThrow(() -> new NotFoundException("Product not found: " + row.productId()));
   if (!"ACTIVE".equals(product.getStatus())) {
    throw new ConflictException("Inactive products cannot be added to a purchase order: " + product.getSku());
   }
   if (!product.getUnit().isAllowsDecimal() && row.quantity().stripTrailingZeros().scale() > 0) {
    throw new ConflictException("A whole quantity is required for SKU " + product.getSku());
   }
   po.addItem(new PurchaseOrderItem(product, row.quantity(), row.unitCost()));
  }
 }
 private Supplier activeSupplier(UUID id){Supplier s=suppliers.findById(id).orElseThrow(()->new NotFoundException("Supplier not found"));if(!s.isActive())throw new ConflictException("Inactive suppliers cannot be used for new purchase orders");return s;}
 private PurchaseOrder find(UUID id){return orders.findDetailedById(id).orElseThrow(()->new NotFoundException("Purchase order not found"));}
 private PurchaseOrder lock(UUID id) {
  return orders.findDetailedByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Purchase order not found"));
 }
 private void ensureDraft(PurchaseOrder po){requireStatus(po,PurchaseOrderStatus.DRAFT,"Only draft purchase orders can be edited");}
 private void requireStatus(PurchaseOrder po,PurchaseOrderStatus expected,String message){if(po.getStatus()!=expected)throw new ConflictException(message);}
 private void validateDates(LocalDate order,LocalDate expected){if(expected!=null&&expected.isBefore(order))throw new ConflictException("Expected delivery date cannot be before order date");}
 private String generateNumber(){String n="PO-"+java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS").format(java.time.LocalDateTime.now());if(orders.existsByPoNumber(n))throw new ConflictException("Could not generate a unique purchase order number; retry");return n;}
 private String clean(String s){return s==null||s.isBlank()?null:s.trim();}
 private PurchaseOrderResponse response(PurchaseOrder po) {
  boolean commercial = procurementOversight();
  var quantities = commercial ? java.util.Map.<UUID,java.math.BigDecimal>of() : plans.visibleLineQuantities(po.getId());
  var lines = po.getItems().stream().filter(i -> commercial || quantities.containsKey(i.getId())).map(i -> {
   var qty = commercial ? i.getQuantity() : quantities.get(i.getId());
   return new ItemResponse(i.getId(),i.getProduct().getId(),i.getProduct().getName(),i.getProduct().getSku(),qty,
           commercial ? i.getUnitCost() : null,commercial ? i.getLineTotal() : null,commercial ? plans.outstanding(i) : null,plans.totals(i,commercial));
  }).toList();
  return new PurchaseOrderResponse(po.getId(),po.getPoNumber(),po.getSupplier().getId(),po.getSupplier().getName(),
          po.getOrderDate(),po.getExpectedDeliveryDate(),commercial ? po.getNotes() : null,po.getStatus().name(),
          commercial ? po.getSubtotal() : null,lines,po.getCreatedAt(),po.getUpdatedAt());
 }
}
