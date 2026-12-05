package com.distribumind.modules.procurement.domain.model;

import com.distribumind.modules.catalog.domain.model.Product;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Entity @Table(name="purchase_order_items",indexes=@Index(name="ix_po_items_product",columnList="product_id"))
public class PurchaseOrderItem {
 @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="purchase_order_id",nullable=false) private PurchaseOrder purchaseOrder;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="product_id",nullable=false) private Product product;
 @Column(nullable=false,precision=16,scale=3) private BigDecimal quantity;
 @Column(name="unit_cost",nullable=false,precision=16,scale=4) private BigDecimal unitCost;
 @Column(name="line_total",nullable=false,precision=16,scale=2) private BigDecimal lineTotal;
 protected PurchaseOrderItem(){}
 public PurchaseOrderItem(Product product,BigDecimal quantity,BigDecimal unitCost){this.product=product;this.quantity=quantity;this.unitCost=unitCost;this.lineTotal=quantity.multiply(unitCost).setScale(2,RoundingMode.HALF_UP);}
 void setPurchaseOrder(PurchaseOrder po){this.purchaseOrder=po;}
 public UUID getId(){return id;} public Product getProduct(){return product;} public BigDecimal getQuantity(){return quantity;} public BigDecimal getUnitCost(){return unitCost;} public BigDecimal getLineTotal(){return lineTotal;}
}
