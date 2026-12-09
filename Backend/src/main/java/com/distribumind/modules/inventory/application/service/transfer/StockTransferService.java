// package com.distribumind.modules.inventory.application.service.transfer;

// import com.distribumind.shared.exception.ConflictException;
// import com.distribumind.shared.exception.NotFoundException;
// import com.distribumind.modules.catalog.infrastructure.persistence.repository.ProductRepository;
// import com.distribumind.modules.inventory.application.service.InventoryService;
// import com.distribumind.modules.inventory.presentation.dto.transfer.StockTransferDtos.*;
// import com.distribumind.modules.inventory.domain.model.transfer.*;
// import com.distribumind.modules.inventory.infrastructure.persistence.repository.transfer.StockTransferRepository;
// import com.distribumind.modules.warehouses.application.service.WarehouseService;
// import org.springframework.stereotype.Service;
// import org.springframework.transaction.annotation.Transactional;
// import java.util.*;

// @Service @Transactional
// public class StockTransferService {
//  private final StockTransferRepository transfers; private final WarehouseService warehouses; private final ProductRepository products; private final InventoryService inventory;
//  public StockTransferService(StockTransferRepository transfers,WarehouseService warehouses,ProductRepository products,InventoryService inventory){this.transfers=transfers;this.warehouses=warehouses;this.products=products;this.inventory=inventory;}
//  public TransferResponse create(CreateRequest request){
//   if(request.sourceWarehouseId().equals(request.destinationWarehouseId())) throw new ConflictException("Source and destination warehouses must be different");
//   warehouses.requireActive(request.sourceWarehouseId()); warehouses.requireActive(request.destinationWarehouseId());
//   Set<UUID> seen=new HashSet<>(); StockTransfer transfer=new StockTransfer(request.sourceWarehouseId(),request.destinationWarehouseId(),clean(request.notes()));
//   for(ItemRequest line:request.items()){
//    if(!seen.add(line.productId())) throw new ConflictException("A product can appear only once in a transfer");
//    var product=products.findById(line.productId()).orElseThrow(()->new NotFoundException("Product not found: "+line.productId()));
//    if(!"ACTIVE".equals(product.getStatus())) throw new ConflictException("Inactive products cannot be transferred");
//    transfer.addItem(new StockTransferItem(line.productId(),line.quantity()));
//   }
//   return response(transfers.save(transfer));
//  }
//  @Transactional(readOnly=true) public TransferResponse get(UUID id){return response(find(id));}
//  @Transactional(readOnly=true) public List<TransferResponse> list(){return transfers.findAll().stream().map(this::response).toList();}
//  public TransferResponse post(UUID id){
//   StockTransfer transfer=find(id);
//   if(transfer.getStatus()!=StockTransferStatus.DRAFT) throw new ConflictException("Only draft transfers can be posted");
//   List<InventoryService.TransferStockLine> lines=transfer.getItems().stream().map(i->new InventoryService.TransferStockLine(i.getProductId(),i.getQuantity())).toList();
//   inventory.recordTransfer(id,transfer.getSourceWarehouseId(),transfer.getDestinationWarehouseId(),lines);
//   transfer.markPosted(); return response(transfer);
//  }
//  public TransferResponse cancel(UUID id){StockTransfer transfer=find(id);if(transfer.getStatus()!=StockTransferStatus.DRAFT)throw new ConflictException("Only draft transfers can be cancelled");transfer.cancel();return response(transfer);}
//  private StockTransfer find(UUID id){return transfers.findById(id).orElseThrow(()->WarehouseAccess.missing());}
//  private TransferResponse response(StockTransfer t){return new TransferResponse(t.getId(),t.getSourceWarehouseId(),t.getDestinationWarehouseId(),t.getStatus().name(),t.getNotes(),t.getCreatedAt(),t.getPostedAt(),t.getItems().stream().map(i->new ItemResponse(i.getId(),i.getProductId(),i.getQuantity())).toList());}
//  private String clean(String s){return s==null||s.isBlank()?null:s.trim();}
// }




package com.distribumind.modules.inventory.application.service.transfer;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import java.util.HashSet;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.distribumind.modules.catalog.infrastructure.persistence.repository.ProductRepository;
import com.distribumind.modules.inventory.application.service.InventoryService;
import com.distribumind.modules.inventory.domain.model.transfer.StockTransfer;
import com.distribumind.modules.inventory.domain.model.transfer.StockTransferItem;
import com.distribumind.modules.inventory.domain.model.transfer.StockTransferStatus;
import com.distribumind.modules.inventory.infrastructure.persistence.repository.transfer.StockTransferRepository;
import com.distribumind.modules.inventory.presentation.dto.transfer.StockTransferDtos.CreateRequest;
import com.distribumind.modules.inventory.presentation.dto.transfer.StockTransferDtos.ItemRequest;
import com.distribumind.modules.inventory.presentation.dto.transfer.StockTransferDtos.ItemResponse;
import com.distribumind.modules.inventory.presentation.dto.transfer.StockTransferDtos.TransferResponse;
import com.distribumind.modules.warehouses.application.service.WarehouseService;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;

@Service
@Transactional
public class StockTransferService {
    private final WarehouseAccess access;

    private final com.distribumind.shared.approval.IndependentApproval reviews;
    private final StockTransferRepository transfers;
    private final WarehouseService warehouses;
    private final ProductRepository products;
    private final InventoryService inventory;
    private final AuditService audit;
    private final CurrentUserFacade user;

    public StockTransferService(WarehouseAccess access,
            com.distribumind.shared.approval.IndependentApproval reviews, StockTransferRepository transfers,
            WarehouseService warehouses,
            ProductRepository products,
            InventoryService inventory,
            AuditService audit,
            CurrentUserFacade user
    ) {
        this.access = access;
        this.reviews = reviews;
        this.transfers = transfers;
        this.warehouses = warehouses;
        this.products = products;
        this.inventory = inventory;
        this.audit = audit;
        this.user = user;
    }

    public TransferResponse create(CreateRequest request) {

        if (request.sourceWarehouseId().equals(request.destinationWarehouseId())) {
            throw new ConflictException(
                    "Source and destination warehouses must be different"
            );
        }

        boolean sourceRequest = access.assignedSites().contains(request.sourceWarehouseId());
        UUID authoritySite = sourceRequest ? request.sourceWarehouseId() : request.destinationWarehouseId();
        if (sourceRequest) access.requireOperation(authoritySite, "WAREHOUSE");
        else access.requirePrimary(authoritySite);
        access.requireCommercialSite(sourceRequest ? request.destinationWarehouseId() : request.sourceWarehouseId());
        warehouses.requireActive(request.sourceWarehouseId());
        warehouses.requireActive(request.destinationWarehouseId());

        Set<UUID> seenProducts = new HashSet<>();

        StockTransfer transfer = new StockTransfer(
                request.sourceWarehouseId(),
                request.destinationWarehouseId(),
                clean(request.notes())
        );

        for (ItemRequest line : request.items()) {

            if (!seenProducts.add(line.productId())) {
                throw new ConflictException(
                        "A product can appear only once in a transfer"
                );
            }

            var product = products.findById(line.productId())
                    .orElseThrow(() -> new NotFoundException(
                            "Product not found: " + line.productId()
                    ));

            if (!"ACTIVE".equals(product.getStatus())) {
                throw new ConflictException(
                        "Inactive products cannot be transferred"
                );
            }

            ////////////////
            if (!product.getUnit().isAllowsDecimal()
              && line.quantity().stripTrailingZeros().scale() > 0) {

              throw new ConflictException(
              "This product unit does not allow decimal quantities"
              );
            }
            ////////////////////

            transfer.addItem(
                    new StockTransferItem(
                            line.productId(),
                            line.quantity()
                    )
            );
        }

        StockTransfer savedTransfer = transfers.save(transfer);

        reviews.request("TRANSFER_RELEASE",savedTransfer.getId(),"WAREHOUSE",
                access.assignmentId(authoritySite, !sourceRequest), material(savedTransfer));
        return response(savedTransfer);
    }

    @Transactional(readOnly = true)
    public TransferResponse get(UUID id) {
        StockTransfer transfer = find(id);
        requireParticipant(transfer);
        return response(transfer);
    }

    @Transactional(readOnly = true)
    public List<TransferResponse> list() {
        return (access.hasRole("MANAGER") ? transfers.findAll() : transfers.findForActor(access.actor()))
                .stream()
                .map(this::response)
                .toList();
    }

    public TransferResponse post(UUID id) {
        requireParticipant(find(id));
        throw new ConflictException("Use source dispatch and destination receipt for this transfer");
    }

    private void requireParticipant(StockTransfer transfer) {
        if (access.hasRole("MANAGER")) return;
        var sites = access.assignedSites();
        if (!sites.contains(transfer.getSourceWarehouseId()) && !sites.contains(transfer.getDestinationWarehouseId())) {
            throw WarehouseAccess.missing();
        }
    }

    private Object material(StockTransfer transfer) {
        return java.util.Arrays.asList(transfer.getSourceWarehouseId(), transfer.getDestinationWarehouseId(),
                transfer.getNotes(), transfer.getItems().stream()
                .sorted(java.util.Comparator.comparing(StockTransferItem::getProductId))
                .map(i -> java.util.List.of(i.getProductId(), i.getQuantity())).toList());
    }

    public TransferResponse dispatch(UUID id) {
        StockTransfer transfer = lock(id);
        if (!access.canOperate(transfer.getSourceWarehouseId(), true)) throw WarehouseAccess.missing();
        if (transfer.getStatus() == StockTransferStatus.DRAFT) reviews.lockParticipants("TRANSFER_RELEASE", id);
        access.requirePrimary(transfer.getSourceWarehouseId());
        if (transfer.getStatus() != StockTransferStatus.DRAFT) {
            throw new ConflictException("Only draft transfers can be dispatched");
        }
        List<InventoryService.TransferStockLine> lines = transfer.getItems().stream()
                .map(item -> new InventoryService.TransferStockLine(item.getProductId(), item.getQuantity()))
                .sorted(Comparator.comparing(InventoryService.TransferStockLine::productId))
                .toList();
        reviews.approve("TRANSFER_RELEASE",id,"WAREHOUSE",material(transfer));
        inventory.dispatchTransfer(id, transfer.getSourceWarehouseId(), transfer.getDestinationWarehouseId(), lines);
        transfer.markDispatched();
        record(id, "DISPATCHED");
        return response(transfer);
    }

    public TransferResponse receive(UUID id) {
        StockTransfer transfer = lock(id);
        access.requireOperation(transfer.getDestinationWarehouseId(),"WAREHOUSE");
        if (transfer.getStatus() != StockTransferStatus.IN_TRANSIT) {
            throw new ConflictException("Only in-transit transfers can be received");
        }
        inventory.receiveTransfer(id, transfer.getDestinationWarehouseId(), transfer.getItems().size());
        transfer.markReceived();
        record(id, "RECEIVED");
        return response(transfer);
    }

    public TransferResponse cancel(UUID id) {
        StockTransfer transfer = lock(id);
        access.requirePrimary(transfer.getSourceWarehouseId());

        if (transfer.getStatus() != StockTransferStatus.DRAFT) {
            throw new ConflictException(
                    "Only draft transfers can be cancelled"
            );
        }

        transfer.cancel();
        record(id, "CANCELLED");

        return response(transfer);
    }

    private void record(UUID id, String action) {
        audit.record(user.currentUserId().orElse(null), "STOCK_TRANSFER_" + action,
                "STOCK_TRANSFER", id.toString(), "Warehouse transfer " + action.toLowerCase(java.util.Locale.ROOT));
    }

    private StockTransfer find(UUID id) {
        return transfers.findById(id)
                .orElseThrow(() -> WarehouseAccess.missing());
    }

    private StockTransfer lock(UUID id) {
        return transfers.findByIdForUpdate(id)
                .orElseThrow(() -> WarehouseAccess.missing());
    }

    private TransferResponse response(StockTransfer transfer) {

        List<ItemResponse> items = transfer.getItems()
                .stream()
                .map(item -> new ItemResponse(
                        item.getId(),
                        item.getProductId(),
                        item.getQuantity()
                ))
                .toList();

        return new TransferResponse(
                transfer.getId(),
                transfer.getSourceWarehouseId(),
                transfer.getDestinationWarehouseId(),
                transfer.getStatus().name(),
                transfer.getNotes(),
                transfer.getCreatedAt(),
                transfer.getPostedAt(),
                items,
                transfer.getDispatchedAt(),
                allowedActions(transfer)
        );
    }

    private List<String> allowedActions(StockTransfer transfer) {
        if (!access.hasRole("WAREHOUSE")) return List.of();
        if (transfer.getStatus() == StockTransferStatus.IN_TRANSIT
                && access.canOperate(transfer.getDestinationWarehouseId(), false)) return List.of("receive");
        if (transfer.getStatus() != StockTransferStatus.DRAFT
                || !access.canOperate(transfer.getSourceWarehouseId(), true)) return List.of();
        return reviews.canReview("TRANSFER_RELEASE", transfer.getId())
                ? List.of("dispatch", "cancel") : List.of("cancel");
    }

    private String clean(String value) {
        return value == null || value.isBlank()
                ? null
                : value.trim();
    }
}
