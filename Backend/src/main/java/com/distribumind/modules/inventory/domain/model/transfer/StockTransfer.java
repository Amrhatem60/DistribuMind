package com.distribumind.modules.inventory.domain.model.transfer;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "stock_transfers")
public class StockTransfer {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name="source_warehouse_id", nullable=false) private UUID sourceWarehouseId;
    @Column(name="destination_warehouse_id", nullable=false) private UUID destinationWarehouseId;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=20) private StockTransferStatus status = StockTransferStatus.DRAFT;
    @Column(length=500) private String notes;
    @Column(name="created_at", nullable=false, updatable=false) private Instant createdAt;
    @Column(name="posted_at") private Instant postedAt;
    @Column(name="dispatched_at") private Instant dispatchedAt;
    @Column(name="received_at") private Instant receivedAt;
    @OneToMany(mappedBy="transfer", cascade=CascadeType.ALL, orphanRemoval=true, fetch=FetchType.LAZY)
    @OrderBy("id ASC") private List<StockTransferItem> items = new ArrayList<>();
    protected StockTransfer() {}
    public StockTransfer(UUID source, UUID destination, String notes) { this.sourceWarehouseId=source; this.destinationWarehouseId=destination; this.notes=notes; }
    public void addItem(StockTransferItem item) { item.attach(this); items.add(item); }
    public void markPosted() { this.status=StockTransferStatus.POSTED; this.postedAt=Instant.now(); }
    public void markDispatched() { this.status=StockTransferStatus.IN_TRANSIT; this.dispatchedAt=Instant.now(); }
    public void markReceived() { markPosted(); this.receivedAt=postedAt; }
    public Instant getDispatchedAt() { return dispatchedAt; }
    public void cancel() { this.status=StockTransferStatus.CANCELLED; }
    @PrePersist void onCreate(){createdAt=Instant.now();}
    public UUID getId(){return id;} public UUID getSourceWarehouseId(){return sourceWarehouseId;} public UUID getDestinationWarehouseId(){return destinationWarehouseId;}
    public StockTransferStatus getStatus(){return status;} public String getNotes(){return notes;} public Instant getCreatedAt(){return createdAt;} public Instant getPostedAt(){return postedAt;} public List<StockTransferItem> getItems(){return items;}
}
