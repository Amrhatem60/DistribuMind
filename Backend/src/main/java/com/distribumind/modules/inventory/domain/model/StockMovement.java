package com.distribumind.modules.inventory.domain.model;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="stock_movements", indexes={@Index(name="ix_stock_movements_product_warehouse_date",columnList="product_id,warehouse_id,created_at")})
public class StockMovement {
 @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
 @Column(name="product_id",nullable=false) private UUID productId;
 @Column(name="warehouse_id",nullable=false) private UUID warehouseId;
 @Enumerated(EnumType.STRING) @Column(name="movement_type",nullable=false,length=30) private StockMovementType movementType;
 @Column(name="quantity_delta",nullable=false,precision=16,scale=3) private BigDecimal quantityDelta;
 @Column(name="reference_type",nullable=false,length=40) private String referenceType;
 @Column(name="reference_id") private UUID referenceId;
 @Column(length=500) private String reason;
 @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
 @Column(name="unit_cost",precision=14,scale=4) private BigDecimal unitCost;
 @Column(name="created_by") private UUID createdBy;
 @Column(name="operation_id", updatable=false, insertable=false) private UUID operationId;
 protected StockMovement(){}
 public StockMovement(UUID productId,UUID warehouseId,StockMovementType type,BigDecimal delta,String referenceType,UUID referenceId,String reason){this(productId,warehouseId,type,delta,referenceType,referenceId,reason,null,null);}
 public StockMovement(UUID productId,UUID warehouseId,StockMovementType type,BigDecimal delta,String referenceType,UUID referenceId,String reason,BigDecimal unitCost,UUID createdBy){this.productId=productId;this.warehouseId=warehouseId;this.movementType=type;this.quantityDelta=delta;this.referenceType=referenceType;this.referenceId=referenceId;this.reason=reason;this.unitCost=unitCost;this.createdBy=createdBy;}
 @PrePersist void onCreate(){createdAt=Instant.now();}
 public UUID getOperationId(){return operationId;}
 public UUID getId(){return id;} public UUID getProductId(){return productId;} public UUID getWarehouseId(){return warehouseId;} public StockMovementType getMovementType(){return movementType;} public BigDecimal getQuantityDelta(){return quantityDelta;} public String getReferenceType(){return referenceType;} public UUID getReferenceId(){return referenceId;} public String getReason(){return reason;} public Instant getCreatedAt(){return createdAt;} public BigDecimal getUnitCost(){return unitCost;} public UUID getCreatedBy(){return createdBy;}
}
