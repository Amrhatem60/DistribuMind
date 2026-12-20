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

import static com.distribumind.modules.inventory.domain.model.transfer.StockTransferStatus.*;
import static com.distribumind.modules.inventory.presentation.dto.transfer.StockTransferDtos.*;

import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.inventory.api.InventoryFacade.StockKey;
import com.distribumind.modules.inventory.api.RetryInventoryTransaction;
import com.distribumind.modules.inventory.application.service.InventoryService;
import com.distribumind.modules.inventory.application.service.InventoryService.TransferStockLine;
import com.distribumind.modules.inventory.domain.model.transfer.StockTransfer;
import com.distribumind.modules.inventory.domain.model.transfer.StockTransferItem;
import com.distribumind.modules.inventory.domain.model.transfer.StockTransferStatus;
import com.distribumind.modules.inventory.infrastructure.persistence.repository.transfer.StockTransferRepository;
import com.distribumind.modules.inventory.infrastructure.persistence.repository.transfer.TransferCustodyRepository;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.distribumind.shared.approval.IndependentApproval;
import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class StockTransferService {
    private static final String REVIEW = "TRANSFER_RELEASE";
    private final WarehouseAccess access;
    private final IndependentApproval reviews;
    private final StockTransferRepository transfers;
    private final TransferCustodyRepository custody;
    private final InventoryService inventory;
    private final AuditService audit;

    public StockTransferService(WarehouseAccess access, IndependentApproval reviews, StockTransferRepository transfers,
                                TransferCustodyRepository custody, InventoryService inventory, AuditService audit) {
        this.access = access;
        this.reviews = reviews;
        this.transfers = transfers;
        this.custody = custody;
        this.inventory = inventory;
        this.audit = audit;
    }

    public TransferResponse create(CreateRequest request) {
        UUID source = request.sourceWarehouseId();
        UUID destination = request.destinationWarehouseId();
        if (source.equals(destination)) throw new ConflictException("Source and destination must differ");
        UUID authority = requestAuthority(source, destination);
        var transfer = new StockTransfer(source, destination, request.notes());
        transfer.beginWorkflow();
        var products = new HashSet<UUID>();
        for (ItemRequest line : request.items()) {
            if (!products.add(line.productId())) throw new ConflictException("A product may appear only once");
            inventory.validateTransferQuantity(line.productId(), line.quantity());
            transfer.addItem(new StockTransferItem(line.productId(), line.quantity()));
        }
        transfers.saveAndFlush(transfer);
        requestReview(transfer, authority);
        audit(transfer, "REQUESTED");
        return response(transfer);
    }

    @Transactional(readOnly = true)
    public TransferResponse get(UUID id) {
        StockTransfer transfer = find(id);
        requireRead(transfer);
        return response(transfer);
    }

    @Transactional(readOnly = true)
    public List<TransferResponse> list() {
        if (access.hasRole("MANAGER") || access.hasRole("SUPER_ADMIN")) return transfers.findAll().stream().map(this::response).toList();
        var result = new java.util.LinkedHashMap<UUID, StockTransfer>();
        transfers.findForActor(access.actor()).forEach(t -> result.put(t.getId(), t));
        if (access.hasRole("FINANCE")) {
            transfers.findAllById(custody.financeTransfers(access.actor())).forEach(t -> result.put(t.getId(), t));
        }
        return result.values().stream().map(this::response).toList();
    }

    public TransferResponse post(UUID id) {
        requireRead(find(id));
        throw new ConflictException("Direct posting is held. Use the approved transfer workflow");
    }

    public TransferResponse dispatch(UUID id) {
        access.requireOperation(find(id).getSourceWarehouseId(), "WAREHOUSE");
        throw new ConflictException("Dispatch requires a command identity, released revision and handover evidence");
    }

    public TransferResponse receive(UUID id) {
        access.requireOperation(find(id).getDestinationWarehouseId(), "WAREHOUSE");
        throw new ConflictException("Receipt requires a command identity, quantities and custody evidence");
    }

    public TransferResponse cancel(UUID id) {
        StockTransfer transfer = lock(id);
        access.requirePrimary(transfer.getSourceWarehouseId());
        if (transfer.getRevision() != null || transfer.getStatus() != DRAFT) {
            throw new ConflictException("Use the controlled cancellation command for this transfer");
        }
        transfer.cancel();
        audit(transfer, "CANCELLED");
        return response(transfer);
    }

    @RetryInventoryTransaction
    public TransferResponse command(UUID id, Action action, Command request) {
        StockTransfer transfer = lock(id);
        authorize(transfer, action, request);
        if (transfer.getRevision() == null) throw new ConflictException("Legacy transfer lacks B2 custody evidence");
        if (custody.replay(id, action, request)) return response(transfer);
        if (request.revision() != transfer.getRevision()) {
            throw new ConflictException("The transfer revision changed. Refresh and review the current transfer");
        }
        Discrepancy resolving = action == Action.RESOLVE ? requireOpenCase(transfer, request.caseId()) : null;
        custody.event(id, access.actor(), action, request);
        switch (action) {
            case REVISE -> revise(transfer, request);
            case RESERVE -> reserve(transfer);
            case RELEASE -> release(transfer);
            case DISPATCH -> dispatch(transfer, request);
            case RECEIVE -> receive(transfer, request);
            case INVESTIGATE -> investigate(transfer, request);
            case PROPOSE -> propose(transfer, request);
            case CONFIRM_SOURCE, CONFIRM_DESTINATION, APPROVE_LOSS -> confirm(transfer, action, request);
            case RESOLVE -> resolve(transfer, request, resolving);
            case CLOSE -> close(transfer, request);
            case CANCEL -> cancel(transfer, request);
        }
        audit(transfer, action.name());
        return response(transfer);
    }

    private void authorize(StockTransfer transfer, Action action, Command command) {
        UUID source = transfer.getSourceWarehouseId();
        UUID destination = transfer.getDestinationWarehouseId();
        var history = transfer.getRevision() == null ? List.<Event>of() : custody.events(transfer.getId());
        Event proposal = event(history, command.caseId(), Action.PROPOSE);
        switch (action) {
            case REVISE -> {
                requestAuthority(source, destination);
                if (transfer.getRevision() != null && !reviews.requester(REVIEW, transfer.getReleaseReviewId()).equals(access.actor())
                        && history.stream().noneMatch(e -> e.action() == Action.REVISE && e.id().equals(command.commandId())
                                && e.actorId().equals(access.actor()))) throw WarehouseAccess.missing();
            }
            case RELEASE -> {
                if (transfer.getRevision() != null) reviews.lockParticipants(REVIEW, transfer.getReleaseReviewId());
                access.requirePrimary(source);
            }
            case DISPATCH -> {
                if (transfer.getRevision() != null) {
                    Event release = releaseEvent(transfer, history);
                    if (release != null) reviews.lockParticipants(REVIEW, transfer.getReleaseReviewId(), release.actorId());
                }
                access.requireOperation(source, "WAREHOUSE");
                access.requireCommercialSite(destination);
            }
            case RESERVE -> {
                access.requireOperation(source, "WAREHOUSE");
                access.requireCommercialSite(destination);
            }
            case RECEIVE -> access.requireOperation(destination, "WAREHOUSE");
            case CANCEL, CLOSE, CONFIRM_SOURCE -> access.requirePrimary(source);
            case CONFIRM_DESTINATION -> access.requirePrimary(destination);
            case INVESTIGATE, PROPOSE -> {
                if (access.assignedSites().contains(destination)) access.requireOperation(destination, "WAREHOUSE");
                else access.requireOperation(source, "WAREHOUSE");
            }
            case APPROVE_LOSS -> {
                access.lockCommercialCapability("FINANCE");
                if (proposal == null || !access.actor().equals(proposal.evidence().financeReviewerId())) {
                    throw WarehouseAccess.missing();
                }
            }
            case RESOLVE -> {
                if (proposal == null) throw WarehouseAccess.missing();
                UUID site = proposal.evidence().disposition() == Disposition.RECEIVE ? destination : source;
                access.requireOperation(site, "WAREHOUSE");
            }
        }
    }

    private void requestReview(StockTransfer transfer, UUID authority) {
        reviews.request(REVIEW, transfer.getReleaseReviewId(), "WAREHOUSE",
                access.assignmentId(authority, !authority.equals(transfer.getSourceWarehouseId())), material(transfer));
    }

    private UUID requestAuthority(UUID source, UUID destination) {
        if (access.hasRole("SUPER_ADMIN") || access.assignedSites().contains(source)) {
            access.requireOperation(source, "WAREHOUSE");
            access.requireCommercialSite(destination);
            return source;
        }
        access.requirePrimary(destination);
        access.requireCommercialSite(source);
        return destination;
    }

    private Object material(StockTransfer transfer) {
        return java.util.Arrays.asList(transfer.getId(), transfer.getRevision(), transfer.getSourceWarehouseId(),
                transfer.getDestinationWarehouseId(), transfer.getNotes(), transfer.getItems().stream()
                .sorted(Comparator.comparing(StockTransferItem::getId))
                .map(item -> List.of(item.getId(), item.getProductId(), item.getQuantity())).toList());
    }

    private void revise(StockTransfer transfer, Command command) {
        requireState(transfer, DRAFT, RESERVED, RELEASED);
        var changes = lines(transfer, command);
        for (QuantityLine changed : changes) {
            var item = item(transfer, changed.lineId());
            inventory.validateTransferQuantity(item.getProductId(), changed.quantity());
        }
        UUID authority = requestAuthority(transfer.getSourceWarehouseId(), transfer.getDestinationWarehouseId());
        if (transfer.getStatus() != DRAFT) releaseReservations(transfer);
        changes.forEach(line -> item(transfer, line.lineId()).reviseQuantity(line.quantity()));
        transfer.revise(command.evidence() == null ? transfer.getNotes() : command.evidence());
        requestReview(transfer, authority);
    }

    private void reserve(StockTransfer transfer) {
        requireState(transfer, DRAFT);
        lockSourcePools(transfer);
        for (StockTransferItem item : transfer.getItems()) {
            inventory.transferReservation(transfer.getReleaseReviewId(), transfer.getSourceWarehouseId(), line(item), true);
            custody.reserve(item.getId(), transfer.getRevision(), item.getQuantity());
        }
        transfer.markReserved();
    }

    private void release(StockTransfer transfer) {
        requireState(transfer, RESERVED);
        for (StockTransferItem item : transfer.getItems()) requireReservation(transfer, item);
        reviews.approve(REVIEW, transfer.getReleaseReviewId(), "WAREHOUSE", material(transfer));
        transfer.markReleased();
    }

    private void dispatch(StockTransfer transfer, Command command) {
        requireState(transfer, RELEASED);
        required(command.custodian(), "Named custodian");
        required(command.evidence(), "Handover evidence");
        Event release = releaseEvent(transfer, custody.events(transfer.getId()));
        if (release == null || !custody.activeRole(release.actorId(), "WAREHOUSE")
                || !custody.activeRole(reviews.requester(REVIEW, transfer.getReleaseReviewId()), "WAREHOUSE")
                || !custody.liveApproval(transfer.getReleaseReviewId(), transfer.getSourceWarehouseId(),
                        release.actorId(), material(transfer))) {
            throw new ConflictException("The independent release or requester assignment is no longer current");
        }
        lockSourcePools(transfer);
        for (StockTransferItem item : transfer.getItems()) {
            requireReservation(transfer, item);
            inventory.transferReservation(transfer.getReleaseReviewId(), transfer.getSourceWarehouseId(), line(item), false);
            var effect = inventory.shipReservedTransfer(transfer.getId(), transfer.getSourceWarehouseId(), line(item));
            custody.ship(item.getId(), transfer.getRevision(), effect.operation(), item.getQuantity(), effect.value());
            custody.eventLine(command.commandId(), item.getId(), item.getQuantity(), effect.value(), effect.operation());
        }
        transfer.markDispatched();
    }

    private void receive(StockTransfer transfer, Command command) {
        requireState(transfer, IN_TRANSIT);
        String evidence = required(command.evidence(), "Receipt condition and custody evidence");
        var lines = lines(transfer, command);
        inventory.lockStock(lines.stream().filter(line -> line.quantity().signum() > 0)
                .map(line -> new StockKey(transfer.getDestinationWarehouseId(), item(transfer, line.lineId()).getProductId())).toList());
        for (QuantityLine line : lines) {
            var item = item(transfer, line.lineId());
            BigDecimal rejected = Objects.requireNonNullElse(line.rejectedQuantity(), BigDecimal.ZERO);
            if (line.quantity().add(rejected).signum() <= 0) throw new ConflictException("Receipt must account for positive quantity");
            if (line.quantity().signum() > 0) {
                var amount = available(transfer, item.getId()).take(line.quantity());
                credit(transfer, command.commandId(), item, amount, false);
            }
            if (rejected.signum() > 0) {
                var kind = command.kind();
                if (kind != DiscrepancyKind.DAMAGED && kind != DiscrepancyKind.REJECTED) {
                    throw new ConflictException("Select damaged or rejected for non-sellable quantities");
                }
                markDiscrepancy(transfer, command, item, rejected, kind, evidence);
            }
        }
        updateReceived(transfer);
    }

    private void investigate(StockTransfer transfer, Command command) {
        requireState(transfer, IN_TRANSIT);
        if (command.kind() == null) throw new ConflictException("Choose the discrepancy type");
        String evidence = required(command.evidence(), "Discrepancy evidence");
        for (QuantityLine line : lines(transfer, command)) {
            markDiscrepancy(transfer, command, item(transfer, line.lineId()), line.quantity(), command.kind(), evidence);
        }
    }

    private void markDiscrepancy(StockTransfer transfer, Command command, StockTransferItem item,
                                 BigDecimal quantity, DiscrepancyKind kind, String evidence) {
        inventory.validateTransferQuantity(item.getProductId(), quantity);
        var held = available(transfer, item.getId()).take(quantity);
        custody.discrepancy(command.commandId(), item.getId(), kind, held.quantity(), held.value(),
                required(command.location(), "Physical location or last known custody"), evidence);
    }

    private void propose(StockTransfer transfer, Command command) {
        requireOpenCase(transfer, command.caseId());
        required(command.evidence(), "Resolution evidence and carrying-value basis");
        if (command.disposition() == null) throw new ConflictException("Choose a supported disposition");
        if (command.disposition() == Disposition.LOSS && (command.financeReviewerId() == null
                || command.financeReviewerId().equals(access.actor())
                || !custody.activeRole(command.financeReviewerId(), "FINANCE"))) {
            throw new ConflictException("Nominate an independent active Finance reviewer");
        }
        if (command.disposition() != Disposition.LOSS && command.financeReviewerId() != null) {
            throw new ConflictException("Finance review applies to value-changing loss");
        }
    }

    private void confirm(StockTransfer transfer, Action action, Command command) {
        requireOpenCase(transfer, command.caseId());
        required(command.evidence(), "Independent verification evidence");
        List<Event> history = custody.events(transfer.getId());
        Event proposal = event(history, command.caseId(), Action.PROPOSE);
        if (proposal == null || access.actor().equals(proposal.actorId())) {
            throw new ConflictException("Approval requires an independent reviewer of the proposed evidence");
        }
        for (Action approval : List.of(Action.CONFIRM_SOURCE, Action.CONFIRM_DESTINATION, Action.APPROVE_LOSS)) {
            Event previous = event(history, command.caseId(), approval);
            if (approval != action && previous != null && access.actor().equals(previous.actorId())) {
                throw new ConflictException("Source, destination and Finance confirmations require distinct people");
            }
        }
        if (action == Action.APPROVE_LOSS && !siteConfirmations(history, command.caseId())) {
            throw new ConflictException("Finance review requires both warehouse confirmations");
        }
    }

    private void resolve(StockTransfer transfer, Command command, Discrepancy discrepancy) {
        required(command.evidence(), "Disposition handover or approved loss evidence");
        var history = custody.events(transfer.getId());
        Event proposal = event(history, command.caseId(), Action.PROPOSE);
        if (proposal == null || !siteConfirmations(history, command.caseId())) {
            throw new ConflictException("Disposition requires independently verified source and destination evidence");
        }
        var item = item(transfer, discrepancy.lineId());
        var amount = new Amount(discrepancy.quantity(), discrepancy.value());
        switch (proposal.evidence().disposition()) {
            case RECEIVE -> credit(transfer, command.commandId(), item, amount, false);
            case RETURN -> credit(transfer, command.commandId(), item, amount, true);
            case LOSS -> {
                Event finance = event(history, command.caseId(), Action.APPROVE_LOSS);
                if (finance == null || !custody.activeRole(finance.actorId(), "FINANCE")) {
                    throw new ConflictException("Loss requires a current independent Finance approval");
                }
                custody.consume(item.getId(), amount.quantity(), amount.value());
                custody.eventLine(command.commandId(), item.getId(), amount.quantity(), amount.value(), null);
            }
        }
        updateReceived(transfer);
    }

    private void credit(StockTransfer transfer, UUID event, StockTransferItem item, Amount amount, boolean returned) {
        UUID site = returned ? transfer.getSourceWarehouseId() : transfer.getDestinationWarehouseId();
        var effect = inventory.receiveTransferCustody(event, site,
                new TransferStockLine(item.getId(), item.getProductId(), amount.quantity()), amount.value(), returned);
        custody.consume(item.getId(), amount.quantity(), amount.value());
        custody.eventLine(event, item.getId(), amount.quantity(), effect.value(), effect.operation());
    }

    private void updateReceived(StockTransfer transfer) {
        if (custody.balances(transfer.getId()).stream().allMatch(row -> row.remainingQuantity().signum() == 0)) {
            transfer.markReconciledReceipt();
        }
    }

    private void close(StockTransfer transfer, Command command) {
        requireState(transfer, RECEIVED);
        required(command.evidence(), "Reconciliation sign-off evidence");
        var history = custody.events(transfer.getId());
        if (!custody.reconciled(transfer.getId()) || history.stream().noneMatch(e -> e.action() == Action.DISPATCH)) {
            throw new ConflictException("Closure requires reconciled quantity, value and custody evidence");
        }
        transfer.close();
    }

    private void cancel(StockTransfer transfer, Command request) {
        requireState(transfer, DRAFT, RESERVED, RELEASED);
        required(request.evidence(), "Cancellation reason");
        if (transfer.getStatus() != DRAFT) releaseReservations(transfer);
        transfer.cancel();
    }

    private void releaseReservations(StockTransfer transfer) {
        lockSourcePools(transfer);
        for (StockTransferItem item : transfer.getItems()) {
            requireReservation(transfer, item);
            inventory.transferReservation(transfer.getReleaseReviewId(), transfer.getSourceWarehouseId(), line(item), false);
            custody.releaseReservation(item.getId(), transfer.getRevision(), item.getQuantity());
        }
    }

    private void requireReservation(StockTransfer transfer, StockTransferItem item) {
        Custody row = custody.balance(item.getId());
        if (row.revision() != transfer.getRevision() || row.reservedQuantity().compareTo(item.getQuantity()) != 0
                || row.dispatchOperationId() != null) throw new ConflictException("Transfer line reservation is stale or missing");
    }

    private void lockSourcePools(StockTransfer transfer) {
        inventory.lockStock(transfer.getItems().stream()
                .map(item -> new StockKey(transfer.getSourceWarehouseId(), item.getProductId())).toList());
    }

    private Discrepancy requireOpenCase(StockTransfer transfer, UUID id) {
        requireState(transfer, IN_TRANSIT);
        return custody.discrepancies(transfer.getId()).stream()
                .filter(row -> row.id().equals(id) && !row.resolved()).findFirst()
                .orElseThrow(WarehouseAccess::missing);
    }

    private Amount available(StockTransfer transfer, UUID line) {
        Custody row = custody.balance(line);
        BigDecimal quantity = row.remainingQuantity();
        BigDecimal value = row.remainingValue();
        for (Discrepancy held : custody.discrepancies(transfer.getId())) {
            if (held.lineId().equals(line) && !held.resolved()) {
                quantity = quantity.subtract(held.quantity());
                value = value.subtract(held.value());
            }
        }
        return new Amount(quantity, value);
    }

    private record Amount(BigDecimal quantity, BigDecimal value) {
        Amount take(BigDecimal amount) {
            if (amount.signum() <= 0 || amount.compareTo(quantity) > 0 || value.signum() < 0) {
                throw new ConflictException("Quantity exceeds eligible transfer custody");
            }
            return new Amount(amount, amount.compareTo(quantity) == 0 ? value
                    : value.multiply(amount).divide(quantity, 6, RoundingMode.HALF_UP));
        }
    }

    private Event releaseEvent(StockTransfer transfer, List<Event> history) {
        return history.stream().filter(event -> event.action() == Action.RELEASE
                && event.evidence().revision() == transfer.getRevision()).findFirst().orElse(null);
    }

    private static Event event(List<Event> history, UUID id, Action action) {
        return id == null ? null : history.stream().filter(e -> e.action() == action && id.equals(e.caseId()))
                .findFirst().orElse(null);
    }

    private static boolean siteConfirmations(List<Event> history, UUID id) {
        return event(history, id, Action.CONFIRM_SOURCE) != null && event(history, id, Action.CONFIRM_DESTINATION) != null;
    }

    private static TransferStockLine line(StockTransferItem item) {
        return new TransferStockLine(item.getId(), item.getProductId(), item.getQuantity());
    }

    private static StockTransferItem item(StockTransfer transfer, UUID id) {
        return transfer.getItems().stream().filter(item -> item.getId().equals(id)).findFirst()
                .orElseThrow(() -> new ConflictException("Line does not belong to this transfer"));
    }

    private static List<QuantityLine> lines(StockTransfer transfer, Command command) {
        if (command.lines() == null || command.lines().isEmpty()) throw new ConflictException("At least one transfer line is required");
        var ids = new HashSet<UUID>();
        for (var line : command.lines()) {
            item(transfer, line.lineId());
            if (!ids.add(line.lineId())) throw new ConflictException("Transfer lines must be unique within a command");
        }
        return command.lines();
    }

    private static String required(String value, String label) {
        if (value == null || value.isBlank()) throw new ConflictException(label + " is required");
        return value.strip();
    }

    private static void requireState(StockTransfer transfer, StockTransferStatus... permitted) {
        if (!List.of(permitted).contains(transfer.getStatus())) {
            throw new ConflictException("Action is unavailable in transfer state " + transfer.getStatus());
        }
    }

    private void requireRead(StockTransfer transfer) {
        if (access.hasRole("MANAGER") || access.hasRole("SUPER_ADMIN")) return;
        var sites = access.assignedSites();
        if (sites.contains(transfer.getSourceWarehouseId()) || sites.contains(transfer.getDestinationWarehouseId())) return;
        if (access.hasRole("FINANCE") && custody.financeTransfers(access.actor()).contains(transfer.getId())) return;
        throw WarehouseAccess.missing();
    }

    private TransferResponse response(StockTransfer transfer) {
        UUID id = transfer.getId();
        boolean legacy = transfer.getRevision() == null;
        var history = legacy ? List.<Event>of() : custody.events(id);
        var cases = legacy ? List.<Discrepancy>of() : custody.discrepancies(id).stream()
                .map(row -> new Discrepancy(row.id(), row.lineId(), row.kind(), row.quantity(), row.value(),
                        row.location(), row.evidence(), row.resolved(), caseActions(transfer, row, history))).toList();
        String classification = legacy ? legacyClassification(transfer) : null;
        String hold = legacy && List.of(DRAFT, IN_TRANSIT).contains(transfer.getStatus())
                ? ("LEGACY_VALUE_SUPPORTED_CUSTODY_HELD".equals(classification)
                        ? "Legacy source value is supported. Independent receiving custody evidence is required"
                        : "Legacy transfer lacks supported reservation or custody evidence") : null;
        if (!legacy && transfer.getStatus() == RELEASED && !custody.approvalEligible(
                transfer.getReleaseReviewId(), transfer.getSourceWarehouseId())) {
            hold = "Release or requester assignment is no longer current. Revise or cancel this transfer";
        }
        return new TransferResponse(id, transfer.getSourceWarehouseId(), transfer.getDestinationWarehouseId(),
                transfer.getStatus().name(), transfer.getNotes(), transfer.getCreatedAt(), transfer.getPostedAt(),
                transfer.getItems().stream().map(i -> new ItemResponse(i.getId(), i.getProductId(), i.getQuantity())).toList(),
                transfer.getDispatchedAt(), actions(transfer, hold), transfer.getRevision(), transfer.getReceivedAt(),
                transfer.getClosedAt(), hold, classification, legacy ? List.of() : custody.balances(id), history, cases,
                cases.stream().anyMatch(row -> row.allowedActions().contains(Action.PROPOSE))
                        ? custody.financeReviewers(access.actor()) : List.of());
    }

    private String legacyClassification(StockTransfer transfer) {
        return switch (transfer.getStatus()) {
            case DRAFT -> "LEGACY_OPEN";
            case CANCELLED -> "LEGACY_CANCELLED";
            case IN_TRANSIT -> custody.legacyDispatchValueSupported(transfer.getId())
                    ? "LEGACY_VALUE_SUPPORTED_CUSTODY_HELD" : "LEGACY_DISPATCH_EVIDENCE_INCOMPLETE";
            case POSTED -> {
                if (transfer.getDispatchedAt() == null && transfer.getReceivedAt() == null) yield "LEGACY_DIRECT_COMPLETED";
                yield transfer.getDispatchedAt() != null && transfer.getReceivedAt() != null
                        ? "LEGACY_STAGED_COMPLETED" : "LEGACY_COMPLETION_EVIDENCE_INCOMPLETE";
            }
            default -> throw new IllegalStateException("Unexpected historical transfer state");
        };
    }

    private List<String> actions(StockTransfer t, String hold) {
        boolean source = access.canOperate(t.getSourceWarehouseId(), false);
        boolean primary = access.canOperate(t.getSourceWarehouseId(), true);
        boolean destination = access.canOperate(t.getDestinationWarehouseId(), false);
        if (t.getRevision() == null) return t.getStatus() == DRAFT && primary ? List.of("cancel") : List.of();
        var actions = new ArrayList<String>();
        if (List.of(DRAFT, RESERVED, RELEASED).contains(t.getStatus())) {
            if (primary) actions.add("cancel");
            if ((source || access.canOperate(t.getDestinationWarehouseId(), true))
                    && reviews.requester(REVIEW, t.getReleaseReviewId()).equals(access.actor())) actions.add("revise");
        }
        if (t.getStatus() == DRAFT && source) actions.add("reserve");
        if (t.getStatus() == RESERVED && primary && reviews.canReview(REVIEW, t.getReleaseReviewId())) actions.add("release");
        if (t.getStatus() == RELEASED && source && hold == null) actions.add("dispatch");
        if (t.getStatus() == IN_TRANSIT && destination) actions.add("receive");
        if (t.getStatus() == IN_TRANSIT && (source || destination)) actions.add("investigate");
        if (t.getStatus() == RECEIVED && primary) actions.add("close");
        return List.copyOf(actions);
    }

    private List<Action> caseActions(StockTransfer transfer, Discrepancy row, List<Event> history) {
        if (row.resolved()) return List.of();
        var proposal = event(history, row.id(), Action.PROPOSE);
        boolean source = access.canOperate(transfer.getSourceWarehouseId(), false);
        boolean destination = access.canOperate(transfer.getDestinationWarehouseId(), false);
        if (proposal == null) return source || destination ? List.of(Action.PROPOSE) : List.of();
        boolean independent = !proposal.actorId().equals(access.actor());
        var actions = new ArrayList<Action>();
        if (independent && access.canOperate(transfer.getSourceWarehouseId(), true)
                && event(history, row.id(), Action.CONFIRM_SOURCE) == null) actions.add(Action.CONFIRM_SOURCE);
        if (independent && access.canOperate(transfer.getDestinationWarehouseId(), true)
                && event(history, row.id(), Action.CONFIRM_DESTINATION) == null) actions.add(Action.CONFIRM_DESTINATION);
        if (siteConfirmations(history, row.id())) {
            var disposition = proposal.evidence().disposition();
            Event finance = event(history, row.id(), Action.APPROVE_LOSS);
            if (disposition == Disposition.LOSS && (access.hasRole("FINANCE") || access.hasRole("SUPER_ADMIN"))
                    && access.actor().equals(proposal.evidence().financeReviewerId()) && finance == null) actions.add(Action.APPROVE_LOSS);
            if ((disposition == Disposition.RECEIVE && destination)
                    || (disposition == Disposition.RETURN && source)
                    || (disposition == Disposition.LOSS && source && finance != null)) actions.add(Action.RESOLVE);
        }
        return List.copyOf(actions);
    }

    private StockTransfer find(UUID id) {
        return transfers.findById(id).orElseThrow(WarehouseAccess::missing);
    }

    private StockTransfer lock(UUID id) {
        return transfers.findByIdForUpdate(id).orElseThrow(WarehouseAccess::missing);
    }

    private void audit(StockTransfer transfer, String action) {
        audit.record(access.actor(), "STOCK_TRANSFER_" + action, "STOCK_TRANSFER", transfer.getId().toString(),
                "Warehouse transfer " + action.toLowerCase(java.util.Locale.ROOT));
    }
}
