package com.distribumind.modules.procurement.application.service;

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
 public PurchaseOrderService(PurchaseOrderRepository orders,SupplierRepository suppliers,ProductRepository products){this.orders=orders;this.suppliers=suppliers;this.products=products;}
 public PurchaseOrderResponse create(PurchaseOrderRequest r){validateDates(r.orderDate(),r.expectedDeliveryDate()); Supplier s=activeSupplier(r.supplierId()); PurchaseOrder po=new PurchaseOrder(generateNumber(),s,r.orderDate(),r.expectedDeliveryDate(),clean(r.notes())); addItems(po,r.items()); return response(orders.save(po));}
 public PurchaseOrderResponse update(UUID id,PurchaseOrderRequest r){PurchaseOrder po=find(id);ensureDraft(po);validateDates(r.orderDate(),r.expectedDeliveryDate());po.update(activeSupplier(r.supplierId()),r.orderDate(),r.expectedDeliveryDate(),clean(r.notes()));addItems(po,r.items());return response(po);}
 @Transactional(readOnly=true) public Page<PurchaseOrderResponse> list(Pageable pageable){return orders.findAll(pageable).map(this::response);}
 @Transactional(readOnly=true) public PurchaseOrderResponse get(UUID id){return response(find(id));}
 public PurchaseOrderResponse submit(UUID id){PurchaseOrder po=find(id);requireStatus(po,PurchaseOrderStatus.DRAFT,"Only draft purchase orders can be submitted");po.setStatus(PurchaseOrderStatus.SUBMITTED);return response(po);}
 public PurchaseOrderResponse approve(UUID id){PurchaseOrder po=find(id);requireStatus(po,PurchaseOrderStatus.SUBMITTED,"Only submitted purchase orders can be approved");po.setStatus(PurchaseOrderStatus.APPROVED);return response(po);}
 public PurchaseOrderResponse cancel(UUID id){PurchaseOrder po=find(id);if(po.getStatus()!=PurchaseOrderStatus.DRAFT&&po.getStatus()!=PurchaseOrderStatus.SUBMITTED)throw new ConflictException("Only draft or submitted purchase orders can be cancelled");po.setStatus(PurchaseOrderStatus.CANCELLED);return response(po);}
 private void addItems(PurchaseOrder po,java.util.List<ItemRequest> rows){java.util.Set<UUID> seen=new java.util.HashSet<>();for(ItemRequest row:rows){if(!seen.add(row.productId()))throw new ConflictException("A product can appear only once in a purchase order");Product p=products.findById(row.productId()).orElseThrow(()->new NotFoundException("Product not found: "+row.productId()));if(!"ACTIVE".equalsIgnoreCase(p.getStatus()))throw new ConflictException("Inactive products cannot be added to a purchase order: "+p.getSku());po.addItem(new PurchaseOrderItem(p,row.quantity(),row.unitCost()));}po.recalculate();}
 private Supplier activeSupplier(UUID id){Supplier s=suppliers.findById(id).orElseThrow(()->new NotFoundException("Supplier not found"));if(!s.isActive())throw new ConflictException("Inactive suppliers cannot be used for new purchase orders");return s;}
 private PurchaseOrder find(UUID id){return orders.findDetailedById(id).orElseThrow(()->new NotFoundException("Purchase order not found"));}
 private void ensureDraft(PurchaseOrder po){requireStatus(po,PurchaseOrderStatus.DRAFT,"Only draft purchase orders can be edited");}
 private void requireStatus(PurchaseOrder po,PurchaseOrderStatus expected,String message){if(po.getStatus()!=expected)throw new ConflictException(message);}
 private void validateDates(LocalDate order,LocalDate expected){if(expected!=null&&expected.isBefore(order))throw new ConflictException("Expected delivery date cannot be before order date");}
 private String generateNumber(){String n="PO-"+java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS").format(java.time.LocalDateTime.now());if(orders.existsByPoNumber(n))throw new ConflictException("Could not generate a unique purchase order number; retry");return n;}
 private String clean(String s){return s==null||s.isBlank()?null:s.trim();}
 private PurchaseOrderResponse response(PurchaseOrder p){return new PurchaseOrderResponse(p.getId(),p.getPoNumber(),p.getSupplier().getId(),p.getSupplier().getName(),p.getOrderDate(),p.getExpectedDeliveryDate(),p.getNotes(),p.getStatus().name(),p.getSubtotal(),p.getItems().stream().map(i->new ItemResponse(i.getId(),i.getProduct().getId(),i.getProduct().getName(),i.getProduct().getSku(),i.getQuantity(),i.getUnitCost(),i.getLineTotal())).toList(),p.getCreatedAt(),p.getUpdatedAt());}
}
