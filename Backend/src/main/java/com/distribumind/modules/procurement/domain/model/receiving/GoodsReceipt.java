package com.distribumind.modules.procurement.domain.model.receiving;

import com.distribumind.modules.procurement.domain.model.PurchaseOrder;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity @Table(name="goods_receipts", indexes={@Index(name="ix_goods_receipts_po", columnList="purchase_order_id"), @Index(name="ix_goods_receipts_status", columnList="status")})
public class GoodsReceipt {
 @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
 @Column(name="receipt_number", nullable=false, unique=true, length=40) private String receiptNumber;
 @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="purchase_order_id", nullable=false) private PurchaseOrder purchaseOrder;
 @Column(name="received_date", nullable=false) private LocalDate receivedDate;
 @Column(name="warehouse_id", nullable=false) private UUID warehouseId;
 @Column(length=1000) private String notes;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private GoodsReceiptStatus status=GoodsReceiptStatus.DRAFT;
 @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
 @Column(name="updated_at",nullable=false) private Instant updatedAt;
 @OneToMany(mappedBy="goodsReceipt",cascade=CascadeType.ALL,orphanRemoval=true) private List<GoodsReceiptItem> items=new ArrayList<>();
 @Column(name="receiving_plan_id") private UUID receivingPlanId;
 public UUID getReceivingPlanId(){return receivingPlanId;}
 public void bindPlan(UUID planId){receivingPlanId=planId;}
 protected GoodsReceipt() {}
 public GoodsReceipt(String number, PurchaseOrder po, LocalDate date, UUID warehouseId, String notes){this.receiptNumber=number;this.purchaseOrder=po;this.receivedDate=date;this.warehouseId=warehouseId;this.notes=notes;}
 @PrePersist void create(){createdAt=Instant.now();updatedAt=createdAt;} @PreUpdate void update(){updatedAt=Instant.now();}
 public void addItem(GoodsReceiptItem item){items.add(item);item.attach(this);}
 public void setStatus(GoodsReceiptStatus status){this.status=status;}
 public UUID getId(){return id;} public String getReceiptNumber(){return receiptNumber;} public PurchaseOrder getPurchaseOrder(){return purchaseOrder;} public LocalDate getReceivedDate(){return receivedDate;} public UUID getWarehouseId(){return warehouseId;} public String getNotes(){return notes;} public GoodsReceiptStatus getStatus(){return status;} public Instant getCreatedAt(){return createdAt;} public List<GoodsReceiptItem> getItems(){return items;}
}
