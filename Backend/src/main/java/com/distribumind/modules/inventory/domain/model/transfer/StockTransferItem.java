package com.distribumind.modules.inventory.domain.model.transfer;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;
@Entity @Table(name="stock_transfer_items")
public class StockTransferItem {
 @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="transfer_id",nullable=false) private StockTransfer transfer;
 @Column(name="product_id",nullable=false) private UUID productId;
 @Column(nullable=false,precision=16,scale=3) private BigDecimal quantity;
 protected StockTransferItem(){}
 public StockTransferItem(UUID productId,BigDecimal quantity){this.productId=productId;this.quantity=quantity;}
 void attach(StockTransfer transfer){this.transfer=transfer;}
 public void reviseQuantity(BigDecimal quantity){this.quantity=quantity;}
 public UUID getId(){return id;} public UUID getProductId(){return productId;} public BigDecimal getQuantity(){return quantity;}
}
