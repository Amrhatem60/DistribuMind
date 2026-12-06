package com.distribumind.modules.procurement.application.service;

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
 private final PurchaseOrderRepository orders; private final SupplierRepository suppliers; private final ProductRepository products;
 private final AuditService audit;
 private final CurrentUserFacade currentUser;
 public PurchaseOrderService(PurchaseOrderRepository orders, SupplierRepository suppliers, ProductRepository products,
                             AuditService audit, CurrentUserFacade currentUser) {
  this.orders = orders;
  this.suppliers = suppliers;
  this.products = products;
  this.audit = audit;
  this.currentUser = currentUser;
 }
 public PurchaseOrderResponse create(PurchaseOrderRequest r){validateDates(r.orderDate(),r.expectedDeliveryDate()); Supplier s=activeSupplier(r.supplierId()); PurchaseOrder po=new PurchaseOrder(generateNumber(),s,r.orderDate(),r.expectedDeliveryDate(),clean(r.notes())); addItems(po,r.items()); return response(orders.save(po));}
 public PurchaseOrderResponse update(UUID id,PurchaseOrderRequest r){PurchaseOrder po=lock(id);ensureDraft(po);validateDates(r.orderDate(),r.expectedDeliveryDate());po.update(activeSupplier(r.supplierId()),r.orderDate(),r.expectedDeliveryDate(),clean(r.notes()));addItems(po,r.items());return response(po);}
 @Transactional(readOnly=true) public Page<PurchaseOrderResponse> list(Pageable pageable){return orders.findAll(pageable).map(this::response);}
 @Transactional(readOnly=true) public PurchaseOrderResponse get(UUID id){return response(find(id));}
 public PurchaseOrderResponse submit(UUID id){PurchaseOrder po=lock(id);requireStatus(po,PurchaseOrderStatus.DRAFT,"Only draft purchase orders can be submitted");po.setStatus(PurchaseOrderStatus.SUBMITTED);return response(po);}
 public PurchaseOrderResponse approve(UUID id) {
  PurchaseOrder po = lock(id);
  requireStatus(po, PurchaseOrderStatus.SUBMITTED, "Only submitted purchase orders can be approved");
  po.setStatus(PurchaseOrderStatus.APPROVED);
  recordTransition(po);
  return response(po);
 }
 public PurchaseOrderResponse cancel(UUID id, boolean manager) {
  PurchaseOrder po = lock(id);
  PurchaseOrderStatus status = po.getStatus();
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
 private PurchaseOrderResponse response(PurchaseOrder p){return new PurchaseOrderResponse(p.getId(),p.getPoNumber(),p.getSupplier().getId(),p.getSupplier().getName(),p.getOrderDate(),p.getExpectedDeliveryDate(),p.getNotes(),p.getStatus().name(),p.getSubtotal(),p.getItems().stream().map(i->new ItemResponse(i.getId(),i.getProduct().getId(),i.getProduct().getName(),i.getProduct().getSku(),i.getQuantity(),i.getUnitCost(),i.getLineTotal())).toList(),p.getCreatedAt(),p.getUpdatedAt());}
}
