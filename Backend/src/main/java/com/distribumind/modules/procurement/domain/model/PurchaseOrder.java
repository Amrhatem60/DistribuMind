package com.distribumind.modules.procurement.domain.model;

import com.distribumind.modules.suppliers.domain.model.Supplier;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity @Table(name="purchase_orders", indexes={@Index(name="ix_purchase_orders_supplier",columnList="supplier_id"),@Index(name="ix_purchase_orders_status",columnList="status")})
public class PurchaseOrder {
 @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
 @Column(name="po_number",nullable=false,unique=true,length=40) private String poNumber;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="supplier_id",nullable=false) private Supplier supplier;
 @Column(name="order_date",nullable=false) private LocalDate orderDate;
 @Column(name="expected_delivery_date") private LocalDate expectedDeliveryDate;
 @Column(length=1000) private String notes;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private PurchaseOrderStatus status=PurchaseOrderStatus.DRAFT;
 @Column(name="subtotal",nullable=false,precision=16,scale=2) private BigDecimal subtotal=BigDecimal.ZERO;
 @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
 @Column(name="updated_at",nullable=false) private Instant updatedAt;
 @OneToMany(mappedBy="purchaseOrder",cascade=CascadeType.ALL,orphanRemoval=true) private List<PurchaseOrderItem> items=new ArrayList<>();
 @Column(name="prepared_by") private UUID preparedBy;
 public UUID getPreparedBy() { return preparedBy; }
 public void preparedBy(UUID actor) { preparedBy = actor; }
 protected PurchaseOrder(){}
 public PurchaseOrder(String number,Supplier supplier,LocalDate orderDate,LocalDate expectedDate,String notes){this.poNumber=number;this.supplier=supplier;this.orderDate=orderDate;this.expectedDeliveryDate=expectedDate;this.notes=notes;}
 @PrePersist void onCreate(){createdAt=Instant.now();updatedAt=createdAt;} @PreUpdate void onUpdate(){updatedAt=Instant.now();}
 public void update(Supplier supplier,LocalDate orderDate,LocalDate expectedDate,String notes){this.supplier=supplier;this.orderDate=orderDate;this.expectedDeliveryDate=expectedDate;this.notes=notes;this.items.clear();}
 public void addItem(PurchaseOrderItem item){items.add(item);item.setPurchaseOrder(this);recalculate();}
 public void recalculate(){subtotal=items.stream().map(PurchaseOrderItem::getLineTotal).reduce(BigDecimal.ZERO,BigDecimal::add);}
 public void setStatus(PurchaseOrderStatus status){this.status=status;}
 public UUID getId(){return id;} public String getPoNumber(){return poNumber;} public Supplier getSupplier(){return supplier;} public LocalDate getOrderDate(){return orderDate;} public LocalDate getExpectedDeliveryDate(){return expectedDeliveryDate;} public String getNotes(){return notes;} public PurchaseOrderStatus getStatus(){return status;} public BigDecimal getSubtotal(){return subtotal;} public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;} public List<PurchaseOrderItem> getItems(){return items;}
}
