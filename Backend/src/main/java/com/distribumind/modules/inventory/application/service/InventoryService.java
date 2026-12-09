// package com.distribumind.modules.inventory.application.service;
// import com.distribumind.shared.exception.*;
// import com.distribumind.modules.catalog.infrastructure.persistence.repository.ProductRepository;
// import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.*;
// import com.distribumind.modules.inventory.domain.model.*;
// import com.distribumind.modules.inventory.infrastructure.persistence.repository.*;
// import com.distribumind.modules.warehouses.application.service.WarehouseService;
// import org.springframework.data.domain.*;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;
// import java.math.BigDecimal;import java.util.*;
// @Service @Transactional
// public class InventoryService {
//  private final StockMovementRepository movements; private final InventoryBalanceRepository balances; private final ProductRepository products; private final WarehouseService warehouses;
//  public InventoryService(StockMovementRepository movements,InventoryBalanceRepository balances,ProductRepository products,WarehouseService warehouses){this.movements=movements;this.balances=balances;this.products=products;this.warehouses=warehouses;}
//  public void recordGoodsReceipt(UUID receiptId,UUID warehouseId,List<ReceiptStockLine> lines){warehouses.requireActive(warehouseId);for(ReceiptStockLine line:lines){requireActiveProduct(line.productId());apply(line.productId(),warehouseId,line.quantity(),StockMovementType.GOODS_RECEIPT,"GOODS_RECEIPT",receiptId,"Posted goods receipt");}}
//  public void recordTransfer(UUID transferId,UUID sourceWarehouseId,UUID destinationWarehouseId,List<TransferStockLine> lines){
//   warehouses.requireActive(sourceWarehouseId); warehouses.requireActive(destinationWarehouseId);
//   if(sourceWarehouseId.equals(destinationWarehouseId)) throw new ConflictException("Source and destination warehouses must be different");
//   for(TransferStockLine line:lines){
//    requireActiveProduct(line.productId());
//    apply(line.productId(),sourceWarehouseId,line.quantity().negate(),StockMovementType.TRANSFER_OUT,"STOCK_TRANSFER",transferId,"Stock transfer out");
//    apply(line.productId(),destinationWarehouseId,line.quantity(),StockMovementType.TRANSFER_IN,"STOCK_TRANSFER",transferId,"Stock transfer in");
//   }
//  }
//  public StockMovementResponse adjust(AdjustmentRequest r){warehouses.requireActive(r.warehouseId());requireActiveProduct(r.productId());BigDecimal delta=r.direction()==AdjustmentDirection.IN?r.quantity():r.quantity().negate();StockMovementType type=r.direction()==AdjustmentDirection.IN?StockMovementType.ADJUSTMENT_IN:StockMovementType.ADJUSTMENT_OUT;return response(apply(r.productId(),r.warehouseId(),delta,type,"ADJUSTMENT",UUID.randomUUID(),r.reason().trim()));}
//  @Transactional(readOnly=true) public Page<StockMovementResponse> movements(UUID productId,UUID warehouseId,Pageable pageable){Page<StockMovement> p;if(productId!=null&&warehouseId!=null)p=movements.findByProductIdAndWarehouseId(productId,warehouseId,pageable);else if(productId!=null)p=movements.findByProductId(productId,pageable);else if(warehouseId!=null)p=movements.findByWarehouseId(warehouseId,pageable);else p=movements.findAll(pageable);return p.map(this::response);}
//  @Transactional(readOnly=true) public List<StockBalanceResponse> balances(UUID productId,UUID warehouseId){return balances.findBalances(warehouseId,productId).stream().map(x->new StockBalanceResponse(x.getProductId(),x.getWarehouseId(),x.getQuantity())).toList();}
//  private StockMovement apply(UUID productId,UUID warehouseId,BigDecimal delta,StockMovementType type,String refType,UUID refId,String reason){int changed=delta.signum()>=0?balances.applyPositiveDelta(UUID.randomUUID(),productId,warehouseId,delta):balances.applyNegativeDelta(productId,warehouseId,delta);if(changed==0)throw new ConflictException("Insufficient stock: the adjustment would make the warehouse balance negative");return movements.save(new StockMovement(productId,warehouseId,type,delta,refType,refId,reason));}
//  private void requireActiveProduct(UUID id){var p=products.findById(id).orElseThrow(()->new NotFoundException("Product not found"));if(!"ACTIVE".equals(p.getStatus()))throw new ConflictException("Inactive products cannot receive inventory movements");}
//  private StockMovementResponse response(StockMovement m){return new StockMovementResponse(m.getId(),m.getProductId(),m.getWarehouseId(),m.getMovementType().name(),m.getQuantityDelta(),m.getReferenceType(),m.getReferenceId(),m.getReason(),m.getCreatedAt());}
//  public record ReceiptStockLine(UUID productId,BigDecimal quantity){}
//  public record TransferStockLine(UUID productId,BigDecimal quantity){}
// }




























// package com.distribumind.modules.inventory.application.service;

// import java.math.BigDecimal;
// import java.util.List;
// import java.util.UUID;

// import org.springframework.data.domain.Page;
// import org.springframework.data.domain.Pageable;
// import org.springframework.stereotype.Service;
// import org.springframework.transaction.annotation.Transactional;

// import com.distribumind.modules.catalog.infrastructure.persistence.repository.ProductRepository;
// import com.distribumind.modules.inventory.domain.model.StockMovement;
// import com.distribumind.modules.inventory.domain.model.StockMovementType;
// import com.distribumind.modules.inventory.infrastructure.persistence.repository.InventoryBalanceRepository;
// import com.distribumind.modules.inventory.infrastructure.persistence.repository.StockMovementRepository;
// import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.AdjustmentDirection;
// import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.AdjustmentRequest;
// import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.StockBalanceResponse;
// import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.StockMovementResponse;
// import com.distribumind.modules.warehouses.application.service.WarehouseService;
// import com.distribumind.shared.exception.ConflictException;
// import com.distribumind.shared.exception.NotFoundException;

// @Service
// @Transactional
// public class InventoryService {

//     private final StockMovementRepository movements;
//     private final InventoryBalanceRepository balances;
//     private final ProductRepository products;
//     private final WarehouseService warehouses;

//     public InventoryService(
//             StockMovementRepository movements,
//             InventoryBalanceRepository balances,
//             ProductRepository products,
//             WarehouseService warehouses
//     ) {
//         this.movements = movements;
//         this.balances = balances;
//         this.products = products;
//         this.warehouses = warehouses;
//     }

//     public void recordGoodsReceipt(
//             UUID receiptId,
//             UUID warehouseId,
//             List<ReceiptStockLine> lines
//     ) {

//         warehouses.requireActive(warehouseId);

//         for (ReceiptStockLine line : lines) {

//             requireActiveProduct(line.productId());

//             validateQuantity(line.quantity());

//             apply(
//                     line.productId(),
//                     warehouseId,
//                     line.quantity(),
//                     StockMovementType.GOODS_RECEIPT,
//                     "GOODS_RECEIPT",
//                     receiptId,
//                     "Posted goods receipt"
//             );
//         }
//     }

//     public void recordTransfer(
//             UUID transferId,
//             UUID sourceWarehouseId,
//             UUID destinationWarehouseId,
//             List<TransferStockLine> lines
//     ) {

//         warehouses.requireActive(sourceWarehouseId);
//         warehouses.requireActive(destinationWarehouseId);

//         if (sourceWarehouseId.equals(destinationWarehouseId)) {
//             throw new ConflictException(
//                     "Source and destination warehouses must be different"
//             );
//         }

//         for (TransferStockLine line : lines) {

//             requireActiveProduct(line.productId());

//             validateQuantity(line.quantity());

//             // Remove quantity from source warehouse.
//             apply(
//                     line.productId(),
//                     sourceWarehouseId,
//                     line.quantity().negate(),
//                     StockMovementType.TRANSFER_OUT,
//                     "STOCK_TRANSFER",
//                     transferId,
//                     "Stock transfer out"
//             );

//             // Add quantity to destination warehouse.
//             apply(
//                     line.productId(),
//                     destinationWarehouseId,
//                     line.quantity(),
//                     StockMovementType.TRANSFER_IN,
//                     "STOCK_TRANSFER",
//                     transferId,
//                     "Stock transfer in"
//             );
//         }
//     }

//     StockMovementResponse applyReviewedAdjustment(UUID reviewId,AdjustmentRequest request) {

//         warehouses.requireActive(request.warehouseId());

//         requireActiveProduct(request.productId());

//         validateQuantity(request.quantity());

//         BigDecimal delta;
//         StockMovementType type;

//         if (request.direction() == AdjustmentDirection.IN) {

//             delta = request.quantity();
//             type = StockMovementType.ADJUSTMENT_IN;

//         } else {

//             delta = request.quantity().negate();
//             type = StockMovementType.ADJUSTMENT_OUT;
//         }

//         StockMovement movement = apply(
//                 request.productId(),
//                 request.warehouseId(),
//                 delta,
//                 type,
//                 "ADJUSTMENT",
//                 UUID.randomUUID(),
//                 request.reason().trim()
//         );

//         return response(movement);
//     }

//     @Transactional(readOnly = true)
//     public Page<StockMovementResponse> movements(
//             UUID productId,
//             UUID warehouseId,
//             Pageable pageable
//     ) {

//         Page<StockMovement> result;

//         if (productId != null && warehouseId != null) {

//             result = movements.findByProductIdAndWarehouseId(
//                     productId,
//                     warehouseId,
//                     pageable
//             );

//         } else if (productId != null) {

//             result = movements.findByProductId(
//                     productId,
//                     pageable
//             );

//         } else if (warehouseId != null) {

//             result = movements.findByWarehouseId(
//                     warehouseId,
//                     pageable
//             );

//         } else {

//             result = movements.findAll(pageable);
//         }

//         return result.map(this::response);
//     }

//     @Transactional(readOnly = true)
//     public List<StockBalanceResponse> balances(
//             UUID productId,
//             UUID warehouseId
//     ) {

//         return balances.findBalances(warehouseId, productId, access.actor(), access.oversight())
//                 .stream()
//                 .map(row -> new StockBalanceResponse(
//                         row.getProductId(),
//                         row.getWarehouseId(),
//                         row.getQuantity()
//                 ))
//                 .toList();
//     }

//     private StockMovement apply(
//             UUID productId,
//             UUID warehouseId,
//             BigDecimal delta,
//             StockMovementType type,
//             String referenceType,
//             UUID referenceId,
//             String reason
//     ) {

//         if (delta == null || delta.signum() == 0) {
//             throw new ConflictException(
//                     "Stock movement quantity must not be zero"
//             );
//         }

//         int changed;

//         if (delta.signum() > 0) {

//             changed = balances.applyPositiveDelta(
//                     UUID.randomUUID(),
//                     productId,
//                     warehouseId,
//                     delta
//             );

//         } else {

//             changed = balances.applyNegativeDelta(
//                     productId,
//                     warehouseId,
//                     delta
//             );
//         }

//         if (changed == 0) {
//             throw new ConflictException(
//                     "Insufficient stock: the adjustment would make the warehouse balance negative"
//             );
//         }

//         StockMovement movement = new StockMovement(
//                 productId,
//                 warehouseId,
//                 type,
//                 delta,
//                 referenceType,
//                 referenceId,
//                 reason
//         );

//         return movements.save(movement);
//     }

//     private void requireActiveProduct(UUID productId) {

//         var product = products.findById(productId)
//                 .orElseThrow(() -> new NotFoundException(
//                         "Product not found: " + productId
//                 ));

//         if (!"ACTIVE".equals(product.getStatus())) {
//             throw new ConflictException(
//                     "Inactive products cannot receive inventory movements"
//             );
//         }
//     }

//     private void validateQuantity(BigDecimal quantity) {

//         if (quantity == null || quantity.signum() <= 0) {
//             throw new ConflictException(
//                     "Quantity must be greater than zero"
//             );

//         }

//         if (quantity.scale() > 3) {
//             throw new ConflictException(
//                     "Quantity cannot have more than 3 decimal places"
//             );
//         }
//     }

//     private StockMovementResponse response(StockMovement movement) {

//         return new StockMovementResponse(
//                 movement.getId(),
//                 movement.getProductId(),
//                 movement.getWarehouseId(),
//                 movement.getMovementType().name(),
//                 movement.getQuantityDelta(),
//                 movement.getReferenceType(),
//                 movement.getReferenceId(),
//                 movement.getReason(),
//                 movement.getCreatedAt()
//         );
//     }

//     public record ReceiptStockLine(
//             UUID productId,
//             BigDecimal quantity
//     ) {
//     }

//     public record TransferStockLine(
//             UUID productId,
//             BigDecimal quantity
//     ) {
//     }
// }


























package com.distribumind.modules.inventory.application.service;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.shared.exception.*;
import com.distribumind.modules.catalog.infrastructure.persistence.repository.ProductRepository;
import com.distribumind.modules.inventory.api.InventoryFacade;
import com.distribumind.modules.inventory.presentation.dto.InventoryDtos.*;
import com.distribumind.modules.inventory.domain.model.*;
import com.distribumind.modules.inventory.infrastructure.persistence.repository.*;
import com.distribumind.modules.warehouses.application.service.WarehouseService;
import com.distribumind.shared.settings.SystemSettingsService;

import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
@Transactional
public class InventoryService implements InventoryFacade {
    private final WarehouseAccess access;

    private final StockMovementRepository movements;
    private final InventoryBalanceRepository balances;
    private final ProductRepository products;
    private final WarehouseService warehouses;
    private final CurrentUserFacade currentUser;
    private final SystemSettingsService settings;
    private final AuditService audit;

    public InventoryService(WarehouseAccess access,
            StockMovementRepository movements,
            InventoryBalanceRepository balances,
            ProductRepository products,
            WarehouseService warehouses,
            CurrentUserFacade currentUser,
            SystemSettingsService settings,
            AuditService audit
    ) {
        this.access = access;
        this.movements = movements;
        this.balances = balances;
        this.products = products;
        this.warehouses = warehouses;
        this.currentUser = currentUser;
        this.settings = settings;
        this.audit = audit;
    }

    public void recordGoodsReceipt(
            UUID receiptId,
            UUID warehouseId,
            List<ReceiptStockLine> lines
    ) {

        warehouses.requireActive(warehouseId);

        for (ReceiptStockLine line : lines) {

            boolean allowsDecimal =
                    requireActiveProduct(line.productId());

            validateQuantity(line.quantity(), allowsDecimal);
            validateUnitCost(line.unitCost());

            applyGoodsReceipt(
                    line.productId(),
                    warehouseId,
                    receiptId,
                    line.quantity(),
                    line.unitCost()
            );
        }
    }

    public void recordTransfer(
            UUID transferId,
            UUID sourceWarehouseId,
            UUID destinationWarehouseId,
            List<TransferStockLine> lines
    ) {

        warehouses.requireActive(sourceWarehouseId);
        warehouses.requireActive(destinationWarehouseId);

        if (sourceWarehouseId.equals(destinationWarehouseId)) {
            throw new ConflictException(
                    "Source and destination warehouses must be different"
            );
        }

        for (TransferStockLine line : lines) {

            boolean allowsDecimal =
                    requireActiveProduct(line.productId());

            validateQuantity(line.quantity(), allowsDecimal);

            StockMovement transferOut = apply(
                    line.productId(),
                    sourceWarehouseId,
                    line.quantity().negate(),
                    StockMovementType.TRANSFER_OUT,
                    "STOCK_TRANSFER",
                    transferId,
                    "Stock transfer out"
            );

            apply(
                    line.productId(),
                    destinationWarehouseId,
                    line.quantity(),
                    StockMovementType.TRANSFER_IN,
                    "STOCK_TRANSFER",
                    transferId,
                    "Stock transfer in",
                    transferOut.getUnitCost()
            );
        }
    }

    public void dispatchTransfer(
            UUID transferId, UUID sourceWarehouseId, UUID destinationWarehouseId, List<TransferStockLine> lines
    ) {
        warehouses.requireActive(sourceWarehouseId);
        warehouses.requireActive(destinationWarehouseId);
        for (TransferStockLine line : lines) {
            validateQuantity(line.quantity(), requireActiveProduct(line.productId()));
            apply(line.productId(), sourceWarehouseId, line.quantity().negate(),
                    StockMovementType.TRANSFER_OUT, "STOCK_TRANSFER", transferId, "Stock transfer dispatched");
        }
    }

    public void receiveTransfer(UUID transferId, UUID destinationWarehouseId, int expectedLines) {
        warehouses.requireActive(destinationWarehouseId);
        List<StockMovement> outgoing = movements.findByReferenceTypeAndReferenceIdAndMovementTypeOrderByProductId(
                "STOCK_TRANSFER", transferId, StockMovementType.TRANSFER_OUT);
        if (outgoing.size() != expectedLines) {
            throw new ConflictException("Dispatch movements could not be reconciled with the transfer");
        }
        for (StockMovement movement : outgoing) {
            apply(movement.getProductId(), destinationWarehouseId, movement.getQuantityDelta().negate(),
                    StockMovementType.TRANSFER_IN, "STOCK_TRANSFER", transferId,
                    "Stock transfer received", movement.getUnitCost());
        }
    }

    @Override
    public boolean reserveStock(
            UUID productId,
            UUID warehouseId,
            BigDecimal quantity
    ) {
        validatePositiveQuantity(quantity);
        if (!settings.reservationEnabled()) {
            return false;
        }

        warehouses.requireActive(warehouseId);
        boolean allowsDecimal = requireActiveProduct(productId);
        validateQuantity(quantity, allowsDecimal);

        if (balances.reserveAvailableStock(productId, warehouseId, quantity) == 0) {
            throw new ConflictException("Insufficient available stock to reserve");
        }
        return true;
    }

    @Override
    public void releaseReservation(
            UUID productId,
            UUID warehouseId,
            BigDecimal quantity
    ) {
        if (quantity == null || quantity.signum() <= 0 || quantity.scale() > 3) {
            throw new ConflictException("Reservation release quantity must be positive with at most 3 decimals");
        }
        if (balances.releaseReservedStock(productId, warehouseId, quantity) == 0) {
            throw new ConflictException("Cannot release more stock than is reserved");
        }
    }

    @Override
    public BigDecimal issueForFulfilment(UUID fulfilmentId, UUID productId, UUID warehouseId, BigDecimal quantity) {
        warehouses.requireActive(warehouseId);
        validateQuantity(quantity, requireActiveProduct(productId));
        return apply(productId, warehouseId, quantity.negate(), StockMovementType.ISSUE_OUT,
                "SALES_FULFILMENT", fulfilmentId, "Sales order fulfilment").getUnitCost();
    }

    @Override
    public void restockReturn(UUID returnId, UUID productId, UUID warehouseId, BigDecimal quantity, BigDecimal originalCost) {
        warehouses.requireActive(warehouseId);
        validateQuantity(quantity, requireActiveProduct(productId));
        apply(productId, warehouseId, quantity, StockMovementType.RETURN_IN,
                "CUSTOMER_RETURN", returnId, "Accepted customer return", originalCost);
    }

    StockMovementResponse applyReviewedAdjustment(UUID reviewId,AdjustmentRequest request) {

        warehouses.requireActive(request.warehouseId());

        boolean allowsDecimal =
                requireActiveProduct(request.productId());

        validateQuantity(request.quantity(), allowsDecimal);

        BigDecimal delta;
        StockMovementType type;

        if (request.direction() == AdjustmentDirection.IN) {
            delta = request.quantity();
            type = StockMovementType.ADJUSTMENT_IN;
        } else {
            delta = request.quantity().negate();
            type = StockMovementType.ADJUSTMENT_OUT;
        }

        StockMovement movement = apply(
                request.productId(),
                request.warehouseId(),
                delta,
                type,
                "ADJUSTMENT",
                reviewId,
                request.reason().trim()
        );

        audit.record(currentUser.currentUserId().orElse(null), "STOCK_ADJUSTED", "STOCK_MOVEMENT",
                movement.getId().toString(), "Stock adjustment: " + request.reason().trim());
        return response(movement);
    }

    @Transactional(readOnly = true)
    public Page<StockMovementResponse> movements(
            UUID productId,
            UUID warehouseId,
            Pageable pageable
    ) {

        var sort = pageable.getSortOr(org.springframework.data.domain.Sort.by("createdAt").descending());
        var sortable = java.util.Set.of("id","createdAt","productId","warehouseId","movementType","quantityDelta","referenceType","referenceId");
        if (sort.stream().anyMatch(order -> !sortable.contains(order.getProperty()))) {
            throw new IllegalArgumentException("Unsupported movement sort field");
        }
        var page = org.springframework.data.domain.PageRequest.of(pageable.getPageNumber(),pageable.getPageSize(),
                sort.and(org.springframework.data.domain.Sort.by("id")));
        var result = movements.findScoped(productId,warehouseId,access.assignedSites(),access.oversight(),page);
        return result.map(this::response);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<StockBalanceResponse> orderLineBalance(UUID product, UUID site) {
        java.util.Objects.requireNonNull(product);
        java.util.Objects.requireNonNull(site);
        return balances.findBalances(site, product, access.actor(), true).stream().findFirst().map(this::balanceResponse);
    }

    @Transactional
    public List<AvailabilityResponse> salesAvailability(UUID product, UUID site) {
        if (product == null || site == null) return List.of();
        access.requireCommercialSite(site);
        requireActiveProduct(product);
        BigDecimal available = orderLineBalance(product, site)
                .map(StockBalanceResponse::availableQuantity).orElse(BigDecimal.ZERO);
        return List.of(new AvailabilityResponse(product, site, available));
    }

    private StockBalanceResponse balanceResponse(InventoryBalanceRepository.BalanceProjection row) {
        return new StockBalanceResponse(row.getProductId(), row.getWarehouseId(), row.getQuantity(),
                row.getReservedQuantity(), row.getAvailableQuantity(), row.getAverageCost(), row.getAverageCostKnown());
    }

    @Transactional(readOnly = true)
    public List<StockBalanceResponse> balances(
            UUID productId,
            UUID warehouseId
    ) {

        return balances.findBalances(warehouseId, productId, access.actor(), access.oversight())
                .stream()
                .map(this::balanceResponse)
                .toList();
    }

    private StockMovement apply(
            UUID productId,
            UUID warehouseId,
            BigDecimal delta,
            StockMovementType type,
            String referenceType,
            UUID referenceId,
            String reason
    ) {
        return apply(
                productId, warehouseId, delta, type, referenceType, referenceId,
                reason, null
        );
    }

    private StockMovement apply(
            UUID productId,
            UUID warehouseId,
            BigDecimal delta,
            StockMovementType type,
            String referenceType,
            UUID referenceId,
            String reason,
            BigDecimal explicitUnitCost
    ) {

        if (delta == null || delta.signum() == 0) {
            throw new ConflictException(
                    "Stock movement quantity must not be zero"
            );
        }

        int changed;
        BigDecimal unitCost = explicitUnitCost;

        if (delta.signum() > 0) {
            if (type == StockMovementType.TRANSFER_IN || type == StockMovementType.RETURN_IN) {
                changed = balances.applyTransferIn(
                        UUID.randomUUID(), productId, warehouseId, delta,
                        explicitUnitCost
                );
            } else {
                changed = balances.applyPositiveDelta(
                        UUID.randomUUID(), productId, warehouseId, delta
                );
            }
        } else {
            balances.lockBalance(productId, warehouseId);
            var cost = balances.findCost(productId, warehouseId);
            if (explicitUnitCost == null && cost.isPresent()
                    && cost.get().getAverageCostKnown()) {
                unitCost = cost.get().getAverageCost();
            }
            changed = balances.applyNegativeDelta(
                    productId,
                    warehouseId,
                    delta
            );
        }

        if (changed == 0) {
            throw new ConflictException(
                    "Insufficient available stock for this movement"
            );
        }

        StockMovement movement = new StockMovement(
                productId,
                warehouseId,
                type,
                delta,
                referenceType,
                referenceId,
                reason,
                unitCost,
                currentUser.currentUserId().orElse(null)
        );

        return movements.save(movement);
    }

    private StockMovement applyGoodsReceipt(
            UUID productId,
            UUID warehouseId,
            UUID receiptId,
            BigDecimal quantity,
            BigDecimal unitCost
    ) {
        int changed = balances.applyGoodsReceipt(
                UUID.randomUUID(), productId, warehouseId, quantity, unitCost
        );
        if (changed == 0) {
            throw new ConflictException("Unable to update stock for goods receipt");
        }
        return movements.save(new StockMovement(
                productId,
                warehouseId,
                StockMovementType.GOODS_RECEIPT,
                quantity,
                "GOODS_RECEIPT",
                receiptId,
                "Posted goods receipt",
                unitCost,
                currentUser.currentUserId().orElse(null)
        ));
    }

    private boolean requireActiveProduct(UUID productId) {

        var product = products.findById(productId)
                .orElseThrow(() -> new NotFoundException(
                        "Product not found: " + productId
                ));

        if (!"ACTIVE".equals(product.getStatus())) {
            throw new ConflictException(
                    "Inactive products cannot receive inventory movements"
            );
        }

        return product.getUnit().isAllowsDecimal();
    }

    private void validateQuantity(
            BigDecimal quantity,
            boolean allowsDecimal
    ) {
        validatePositiveQuantity(quantity);

        if (!allowsDecimal
                && quantity.stripTrailingZeros().scale() > 0) {

            throw new ConflictException(
                    "This product unit does not allow decimal quantities"
            );
        }
    }

    private void validatePositiveQuantity(BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0) {
            throw new ConflictException(
                    "Quantity must be greater than zero"
            );
        }

        if (quantity.scale() > 3) {
            throw new ConflictException(
                    "Quantity cannot have more than 3 decimal places"
            );
        }
    }

    private void validateUnitCost(BigDecimal unitCost) {
        if (unitCost == null || unitCost.signum() < 0
                || unitCost.scale() > 4
                || unitCost.precision() - unitCost.scale() > 10) {
            throw new ConflictException(
                    "Unit cost must be non-negative and fit numeric(14,4)"
            );
        }
    }

    private StockMovementResponse response(StockMovement movement) {

        return new StockMovementResponse(
                movement.getId(),
                movement.getProductId(),
                movement.getWarehouseId(),
                movement.getMovementType().name(),
                movement.getQuantityDelta(),
                movement.getReferenceType(),
                movement.getReferenceId(),
                movement.getReason(),
                movement.getCreatedAt()
        );
    }

    public record ReceiptStockLine(
            UUID productId,
            BigDecimal quantity,
            BigDecimal unitCost
    ) {
    }

    public record TransferStockLine(
            UUID productId,
            BigDecimal quantity
    ) {
    }
}

