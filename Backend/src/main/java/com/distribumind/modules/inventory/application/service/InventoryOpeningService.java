package com.distribumind.modules.inventory.application.service;

import com.distribumind.modules.inventory.api.RetryInventoryTransaction;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.distribumind.shared.approval.IndependentApproval;
import com.distribumind.shared.exception.ConflictException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class InventoryOpeningService {
    private static final String REVIEW = "INVENTORY_OPENING";
    private final boolean enabled;
    private final WarehouseAccess access;
    private final IndependentApproval approvals;
    private final InventoryPosting posting;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public InventoryOpeningService(@Value("${inventory.opening.enabled:false}") boolean enabled,
                                   WarehouseAccess access, IndependentApproval approvals, InventoryPosting posting,
                                   JdbcTemplate jdbc, ObjectMapper json) {
        this.enabled = enabled;
        this.access = access;
        this.approvals = approvals;
        this.posting = posting;
        this.jdbc = jdbc;
        this.json = json;
    }

    public record Evidence(@NotNull UUID productId, @NotNull UUID warehouseId,
                           @NotNull @DecimalMin("0.001") @Digits(integer=13,fraction=3) BigDecimal quantity,
                           @NotNull @DecimalMin("0") @Digits(integer=13,fraction=3) BigDecimal reserved,
                           @NotNull @DecimalMin("0") @Digits(integer=28,fraction=6) BigDecimal carryingValue,
                           @NotNull Instant cutoff, @NotBlank @Size(max=240) String reconciliationReference,
                           @NotBlank @Size(max=240) String financeCutoffReference) {}

    public UUID request(Evidence evidence) {
        requireEnabled();
        access.requirePrimary(evidence.warehouseId());
        UUID id = UUID.randomUUID();
        approvals.request(REVIEW, id, "WAREHOUSE", access.assignmentId(evidence.warehouseId(), true), evidence);
        return id;
    }
    @RetryInventoryTransaction
    public void approve(UUID id) {
        requireEnabled();
        if (!access.hasRole("FINANCE") && !access.hasRole("SUPER_ADMIN")) throw WarehouseAccess.missing();
        var evidence = jdbc.queryForList("""
                SELECT payload::text FROM operation_reviews WHERE operation=? AND record_id=?
                """, String.class, REVIEW, id).stream().findFirst().map(this::decode).orElseThrow(WarehouseAccess::missing);
        approvals.lockParticipants(REVIEW, id);
        approvals.approve(REVIEW, id, "FINANCE", evidence);
        boolean wholeUnits = jdbc.queryForObject("""
                SELECT NOT u.allows_decimal FROM products p JOIN units u ON u.id=p.unit_id WHERE p.id=?
                """, Boolean.class, evidence.productId());
        if (wholeUnits && (evidence.quantity().stripTrailingZeros().scale() > 0
                || evidence.reserved().stripTrailingZeros().scale() > 0)) {
            throw new ConflictException("Opening quantities are incompatible with the product base unit");
        }
        posting.open(new InventoryPosting.Key(evidence.warehouseId(), evidence.productId()),
                new InventoryPosting.Source(REVIEW, id, evidence.productId(), "OPENING"),
                evidence.quantity(), evidence.reserved(), evidence.carryingValue(), evidence.cutoff(),
                evidence.reconciliationReference() + " | " + evidence.financeCutoffReference(),
                approvals.requester(REVIEW, id), access.actor());
    }

    private Evidence decode(String payload) {
        try {
            return json.readValue(payload, Evidence.class);
        } catch (JsonProcessingException exception) {
            throw new ConflictException("Opening evidence cannot be read");
        }
    }

    private void requireEnabled() {
        if (!enabled) throw new ConflictException("Inventory opening approval is disabled for this environment");
    }
}
