package com.distribumind.modules.inventory.presentation.dto.transfer;
import jakarta.validation.Valid;import jakarta.validation.constraints.*;
import java.math.BigDecimal;import java.time.Instant;import java.util.*;
public final class StockTransferDtos {
 private StockTransferDtos(){}
 public record ItemRequest(@NotNull UUID productId,@NotNull @DecimalMin(value="0.001") @Digits(integer=13,fraction=3) BigDecimal quantity){}
 public record CreateRequest(@NotNull UUID sourceWarehouseId,@NotNull UUID destinationWarehouseId,@NotEmpty List<@Valid ItemRequest> items,@Size(max=500) String notes){}
 public record ItemResponse(UUID id,UUID productId,BigDecimal quantity){}
 public record TransferResponse(UUID id,UUID sourceWarehouseId,UUID destinationWarehouseId,String status,String notes,
         Instant createdAt,Instant postedAt,List<ItemResponse> items,Instant dispatchedAt,List<String> allowedActions,
         Integer revision,Instant receivedAt,Instant closedAt,String hold,String legacyClassification,List<Custody> custody,
         List<Event> history,List<Discrepancy> discrepancies,List<FinanceReviewer> financeReviewers){}
 public record FinanceReviewer(UUID id,String name){}
 public enum Action { REVISE, RESERVE, RELEASE, DISPATCH, RECEIVE, INVESTIGATE, PROPOSE,
     CONFIRM_SOURCE, CONFIRM_DESTINATION, APPROVE_LOSS, RESOLVE, CLOSE, CANCEL }
 public enum DiscrepancyKind { SHORT,DAMAGED,REJECTED,MISSING,UNKNOWN_CUSTODY }
 public enum Disposition { RECEIVE,RETURN,LOSS }
 public record Command(@NotNull UUID commandId,@Min(1) int revision,@Size(max=500) String evidence,
         @Size(max=240) String custodian,@Size(max=240) String location,UUID caseId,
         DiscrepancyKind kind,Disposition disposition,UUID financeReviewerId,
         @Size(max=200) List<@NotNull @Valid QuantityLine> lines){}
 public record QuantityLine(@NotNull UUID lineId,@NotNull @DecimalMin("0") @Digits(integer=13,fraction=3) BigDecimal quantity,
         @DecimalMin("0") @Digits(integer=13,fraction=3) BigDecimal rejectedQuantity){}
 public record Custody(UUID lineId,int revision,BigDecimal reservedQuantity,UUID dispatchOperationId,
         BigDecimal shippedQuantity,BigDecimal shippedValue,BigDecimal remainingQuantity,BigDecimal remainingValue){}
 public record Event(UUID id,Action action,UUID actorId,UUID caseId,Instant recordedAt,Command evidence,List<EventLine> lines){}
 public record EventLine(UUID lineId,BigDecimal quantity,BigDecimal value,UUID operationId){}
 public record Discrepancy(UUID id,UUID lineId,DiscrepancyKind kind,BigDecimal quantity,BigDecimal value,
         String location,String evidence,boolean resolved,List<Action> allowedActions){}
}
