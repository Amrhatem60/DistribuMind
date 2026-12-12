package com.distribumind.modules.procurement.domain.model.receiving;
import com.distribumind.modules.procurement.domain.model.PurchaseOrderItem;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;
@Entity @Table(name="goods_receipt_items", indexes=@Index(name="ix_goods_receipt_items_po_item",columnList="purchase_order_item_id"))
public class GoodsReceiptItem {
 @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="goods_receipt_id",nullable=false) private GoodsReceipt goodsReceipt;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="purchase_order_item_id",nullable=false) private PurchaseOrderItem purchaseOrderItem;
 @Column(name="received_quantity",nullable=false,precision=16,scale=3) private BigDecimal receivedQuantity;
 @Column(name="accepted_quantity",nullable=false,precision=16,scale=3) private BigDecimal acceptedQuantity;
 @Column(name="rejection_location",length=240) private String rejectionLocation;
 @Column(name="rejection_evidence",length=500) private String rejectionEvidence;
 @Column(name="received_unit_id") private UUID receivedUnitId;
 public void recordObservation(UUID unit, String location, String evidence) {
  receivedUnitId=unit;
  rejectionLocation=location;
  rejectionEvidence=evidence;
 }
 public String getRejectionLocation(){return rejectionLocation;}
 public String getRejectionEvidence(){return rejectionEvidence;}
 public UUID getReceivedUnitId(){return receivedUnitId;}
 protected GoodsReceiptItem(){}
 public GoodsReceiptItem(PurchaseOrderItem poItem, BigDecimal receivedQuantity, BigDecimal acceptedQuantity) {
  this.purchaseOrderItem = poItem;
  this.receivedQuantity = receivedQuantity;
  this.acceptedQuantity = acceptedQuantity;
 }
 public BigDecimal getAcceptedQuantity() { return acceptedQuantity; }
 void attach(GoodsReceipt receipt){this.goodsReceipt=receipt;}
 public UUID getId(){return id;} public PurchaseOrderItem getPurchaseOrderItem(){return purchaseOrderItem;} public BigDecimal getReceivedQuantity(){return receivedQuantity;}
}
