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
    @Column(name="b2_revision") private Integer revision;
    @Column(name="release_review_id") private UUID releaseReviewId;
    @Column(name="closed_at") private Instant closedAt;
    @OneToMany(mappedBy="transfer", cascade=CascadeType.ALL, orphanRemoval=true, fetch=FetchType.LAZY)
    @OrderBy("id ASC") private List<StockTransferItem> items = new ArrayList<>();
    protected StockTransfer() {}
    public StockTransfer(UUID source, UUID destination, String notes) { this.sourceWarehouseId=source; this.destinationWarehouseId=destination; this.notes=notes; }
    public void addItem(StockTransferItem item) { item.attach(this); items.add(item); }
    public void markPosted() { this.status=StockTransferStatus.POSTED; this.postedAt=Instant.now(); }
    public void markDispatched() { this.status=StockTransferStatus.IN_TRANSIT; this.dispatchedAt=Instant.now(); }
    public void markReceived() { markPosted(); this.receivedAt=postedAt; }
    public void beginWorkflow() { revision=1; releaseReviewId=UUID.randomUUID(); }
    public void revise(String notes) {
        this.notes=notes;
        revision++;
        releaseReviewId=UUID.randomUUID();
        status=StockTransferStatus.DRAFT;
    }
    public void markReserved() { status=StockTransferStatus.RESERVED; }
    public void markReleased() { status=StockTransferStatus.RELEASED; }
    public void markReconciledReceipt() { status=StockTransferStatus.RECEIVED; receivedAt=Instant.now(); }
    public void close() { status=StockTransferStatus.CLOSED; closedAt=Instant.now(); postedAt=closedAt; }
    public Integer getRevision(){return revision;}
    public UUID getReleaseReviewId(){return releaseReviewId;}
    public Instant getClosedAt(){return closedAt;}
    public Instant getReceivedAt(){return receivedAt;}
    public Instant getDispatchedAt() { return dispatchedAt; }
    public void cancel() { this.status=StockTransferStatus.CANCELLED; }
    @PrePersist void onCreate(){createdAt=Instant.now();}
    public UUID getId(){return id;} public UUID getSourceWarehouseId(){return sourceWarehouseId;} public UUID getDestinationWarehouseId(){return destinationWarehouseId;}
    public StockTransferStatus getStatus(){return status;} public String getNotes(){return notes;} public Instant getCreatedAt(){return createdAt;} public Instant getPostedAt(){return postedAt;} public List<StockTransferItem> getItems(){return items;}
}
