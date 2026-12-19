package com.distribumind.modules.procurement.infrastructure.persistence.repository;
import com.distribumind.modules.procurement.domain.model.PurchaseOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;
public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder,UUID> {
 String SITE_LINK = """
    exists (select 1 from current_warehouse_assignments a where a.user_id=:actor
      and (exists (select 1 from receiving_allocations s join receiving_plans plan on plan.id=s.plan_id where plan.purchase_order_id=p.id and plan.state='ACTIVE' and s.warehouse_id=a.warehouse_id)
        or exists (select 1 from goods_receipts g where g.purchase_order_id=p.id and g.warehouse_id=a.warehouse_id)))
    """;
 @Query(value="select p.* from purchase_orders p where " + SITE_LINK + " order by p.created_at desc,p.id",
        countQuery="select count(*) from purchase_orders p where " + SITE_LINK, nativeQuery=true)
 Page<PurchaseOrder> findForWorker(UUID actor, Pageable page);
 String OPEN = "p.status IN ('SUBMITTED','APPROVED','PARTIALLY_RECEIVED')";
 @Query(value="select p.* from purchase_orders p where " + OPEN + " and (:oversight or " + SITE_LINK + ") order by p.created_at desc,p.id",
        countQuery="select count(*) from purchase_orders p where " + OPEN + " and (:oversight or " + SITE_LINK + ")", nativeQuery=true)
 Page<PurchaseOrder> findOpen(boolean oversight, UUID actor, Pageable page);
 @Query(value="select count(*) from purchase_orders p where " + OPEN + " and (:oversight or " + SITE_LINK + ")"
       + """
         and (cast(:site as uuid) is null
           or exists (select 1 from receiving_allocations s join receiving_plans plan on plan.id=s.plan_id
                      where plan.purchase_order_id=p.id and plan.state='ACTIVE' and s.warehouse_id=:site)
           or exists (select 1 from goods_receipts g where g.purchase_order_id=p.id and g.warehouse_id=:site))
         """, nativeQuery=true)
 long countOpen(boolean oversight, UUID actor, UUID site);
 @Query(value="select exists(select 1 from purchase_orders p where p.id=:id and " + SITE_LINK + ")", nativeQuery=true)
 boolean workerCanRead(UUID id, UUID actor);
 boolean existsByPoNumber(String poNumber);
 @EntityGraph(attributePaths={"supplier","items","items.product"})
 @Query("select po from PurchaseOrder po where po.id = :id") Optional<PurchaseOrder> findDetailedById(@Param("id") UUID id);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select po from PurchaseOrder po where po.id = :id")
 Optional<PurchaseOrder> findDetailedByIdForUpdate(@Param("id") UUID id);
 @EntityGraph(attributePaths={"supplier"}) Page<PurchaseOrder> findAll(Pageable pageable);
}
