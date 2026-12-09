package com.distribumind.modules.procurement.infrastructure.persistence.repository.receiving;
import com.distribumind.modules.procurement.domain.model.receiving.GoodsReceipt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;
public interface GoodsReceiptRepository extends JpaRepository<GoodsReceipt,UUID> {
 org.springframework.data.domain.Page<GoodsReceipt> findByWarehouseIdIn(java.util.Collection<UUID> sites, org.springframework.data.domain.Pageable page);
 @Query(value="""
     SELECT COALESCE(sum(i.received_quantity),0) FROM goods_receipt_items i JOIN goods_receipts g ON g.id=i.goods_receipt_id
     WHERE i.purchase_order_item_id=:line AND g.warehouse_id=:site AND g.status='POSTED'
     """,nativeQuery=true)
 java.math.BigDecimal receivedAtSite(UUID line, UUID site);
 boolean existsByReceiptNumber(String number);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select gr from GoodsReceipt gr where gr.id=:id") Optional<GoodsReceipt> findByIdForUpdate(@Param("id") UUID id);
 @EntityGraph(attributePaths={"purchaseOrder","purchaseOrder.supplier","items","items.purchaseOrderItem","items.purchaseOrderItem.product"})
 @Query("select distinct gr from GoodsReceipt gr where gr.id=:id") Optional<GoodsReceipt> findDetailedById(@Param("id") UUID id);
 @Query("select coalesce(sum(i.receivedQuantity),0) from GoodsReceiptItem i where i.purchaseOrderItem.id=:itemId and i.goodsReceipt.status = com.distribumind.modules.procurement.domain.model.receiving.GoodsReceiptStatus.POSTED")
 java.math.BigDecimal sumReceivedForOrderItem(@Param("itemId") UUID itemId);
}
