package com.distribumind.modules.inventory.application.service;

import static com.distribumind.modules.inventory.application.service.InventoryValuation.State;
import static com.distribumind.modules.inventory.application.service.InventoryValuation.ZERO;

import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(propagation = Propagation.MANDATORY)
public class InventoryPosting {
    private final JdbcTemplate jdbc;

    InventoryPosting(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record Key(UUID warehouse, UUID product) {}

    record Source(String type, UUID document, UUID line, String event) {
        UUID operationId() {
            return UUID.nameUUIDFromBytes((type + "/" + document + "/" + line + "/" + event)
                    .getBytes(StandardCharsets.UTF_8));
        }
    }

    record Result(UUID operation, UUID movement, BigDecimal carryingDelta, BigDecimal unitCost) {}

    record CapturedLine(UUID line, BigDecimal value) {}

    CapturedLine capturedLine(UUID operation) {
        if (operation == null) return null;
        return jdbc.query("SELECT source_line_id,carrying_value_delta FROM inventory_operations WHERE id=?",
                (rs, row) -> new CapturedLine(rs.getObject(1, UUID.class), rs.getBigDecimal(2)), operation)
                .stream().findFirst().orElse(null);
    }

    private record Pool(UUID id, BigDecimal quantity, BigDecimal reserved, BigDecimal knownValue, State state,
                        Instant cutoff) {}

    void lockPools(List<Key> keys) {
        for (Key key : keys.stream().distinct()
                .sorted(Comparator.comparing(Key::warehouse).thenComparing(Key::product)).toList()) {
            lock(key);
        }
    }

    Result move(Key key, Source source, BigDecimal delta, BigDecimal incomingValue, String provenance,
                String reason, UUID requester, UUID reviewer) {
        String hash = hash(key, decimal(delta), decimal(incomingValue), provenance, reason);
        Pool pool = lock(key);
        UUID operation = source.operationId();
        Result previous = replay(operation, hash);
        if (previous != null) return previous;
        if (delta.signum() < 0 && pool.quantity().subtract(pool.reserved()).compareTo(delta.negate()) < 0) {
            throw new ConflictException("Insufficient available stock for this movement");
        }
        requireCurrentCutoff(pool);
        var effect = InventoryValuation.apply(pool.quantity(), pool.knownValue(), pool.state(), delta, incomingValue);
        if (!append(source, key, delta, ZERO, effect.carryingDelta(), effect.unitCost(),
                provenance, effect.state(), hash, reason, requester, reviewer, null)) {
            return requireReplay(operation, hash);
        }
        return recordMovement(key, source, pool, delta, effect, reason, requester, reviewer);
    }

    private Result recordMovement(Key key, Source source, Pool pool, BigDecimal delta,
                                  InventoryValuation.Effect effect, String reason, UUID requester, UUID reviewer) {
        UUID movement = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO stock_movements(id,product_id,warehouse_id,movement_type,quantity_delta,
                    reference_type,reference_id,reason,created_at,unit_cost,created_by,operation_id)
                VALUES (?,?,?,?,?,?,?,?,clock_timestamp(),?,?,?)
                """, movement, key.product(), key.warehouse(), source.event(), delta, source.type(), source.document(),
                reason, legacyCost(effect.unitCost()), reviewer == null ? requester : reviewer, source.operationId());
        update(pool, effect.quantity(), pool.reserved(), effect.knownValue(), effect.state(), pool.cutoff());
        return new Result(source.operationId(), movement, effect.carryingDelta(), effect.unitCost());
    }

    record ReceiptCompensation(UUID sourceReceipt, UUID sourceLine, UUID correction, UUID site, UUID product,
                               BigDecimal originalAccepted, BigDecimal quantity, String reason, UUID requester,
                               UUID reviewer, Instant admissibleFrom, Instant admissibleUntil) {}

    public record CompensationResult(UUID operation, String holdReason) {
        private static CompensationResult held(String reason) {
            return new CompensationResult(null, reason);
        }
    }

    private record OriginalReceipt(UUID operation, BigDecimal value, OffsetDateTime recordedAt) {}
    private record Reversed(BigDecimal quantity, BigDecimal value) {}

    CompensationResult compensateReceipt(ReceiptCompensation command) {
        Key key = new Key(command.site(), command.product());
        lockPoolKey(key);
        Pool pool = jdbc.query("""
                SELECT id,quantity,reserved_qty,known_value,valuation_state,valuation_cutoff FROM stock_balances
                WHERE product_id=? AND warehouse_id=? FOR UPDATE
                """, InventoryPosting::readPool, key.product(), key.warehouse()).stream().findFirst().orElse(null);
        var original = jdbc.query("""
                SELECT o.id,o.carrying_value_delta,o.recorded_at FROM inventory_operations o
                JOIN stock_movements m ON m.operation_id=o.id
                WHERE o.source_type='GOODS_RECEIPT' AND o.event='GOODS_RECEIPT' AND o.source_id=?
                  AND o.source_line_id=? AND o.product_id=? AND o.warehouse_id=? AND o.quantity_delta=?
                  AND o.cost_provenance='PO_ACQUISITION' AND o.carrying_value_delta IS NOT NULL
                """, (rs,row) -> new OriginalReceipt(rs.getObject(1, UUID.class),rs.getBigDecimal(2),
                        rs.getObject(3, OffsetDateTime.class)), command.sourceReceipt(), command.sourceLine(),
                key.product(), key.warehouse(), command.originalAccepted()).stream().findFirst().orElse(null);
        if (original == null) return CompensationResult.held("ORIGINAL_VALUE_NOT_PROVEN");
        if (pool == null || pool.state() != State.KNOWN) return CompensationResult.held("POOL_VALUE_NOT_COMPLETE");
        var effectiveAt = jdbc.queryForObject("SELECT clock_timestamp()", OffsetDateTime.class).toInstant();
        if (effectiveAt.isBefore(command.admissibleFrom()) || !effectiveAt.isBefore(command.admissibleUntil())
                || (pool.cutoff() != null && (effectiveAt.isBefore(pool.cutoff())
                    || original.recordedAt().toInstant().isBefore(pool.cutoff())))) {
            return CompensationResult.held("INELIGIBLE_POSTING_PERIOD_OR_CUTOFF");
        }
        if (pool.reserved().signum() > 0 || Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM inventory_operations
                    WHERE warehouse_id=? AND product_id=? AND recorded_at>=? AND id<>?
                    AND compensates_id IS DISTINCT FROM ?)
                OR EXISTS (SELECT 1 FROM stock_movements WHERE warehouse_id=? AND product_id=?
                    AND created_at>=? AND operation_id IS NULL)
                """, Boolean.class, key.warehouse(), key.product(), original.recordedAt(), original.operation(),
                original.operation(), key.warehouse(), key.product(), original.recordedAt()))) {
            return CompensationResult.held("DEPENDENT_OR_RESERVED_INVENTORY");
        }
        var reversed = jdbc.queryForObject("""
                SELECT coalesce(-sum(quantity_delta),0),coalesce(-sum(carrying_value_delta),0)
                FROM inventory_operations WHERE compensates_id=?
                """, (rs,row) -> new Reversed(rs.getBigDecimal(1),rs.getBigDecimal(2)), original.operation());
        BigDecimal total = reversed.quantity().add(command.quantity());
        if (command.quantity().signum() <= 0 || total.compareTo(command.originalAccepted()) > 0) {
            return CompensationResult.held("ORIGINAL_QUANTITY_EXHAUSTED");
        }
        BigDecimal amount = InventoryValuation.cumulativeReceiptValue(original.value(), total,
                command.originalAccepted()).subtract(reversed.value());
        BigDecimal remaining = pool.quantity().subtract(command.quantity());
        BigDecimal value = pool.knownValue().subtract(amount);
        if (amount.signum() < 0 || remaining.signum() < 0 || value.signum() < 0
                || (remaining.signum() == 0 && value.signum() != 0)) {
            return CompensationResult.held("INCONSISTENT_CARRYING_VALUE");
        }
        Source source = new Source("RECEIPT_CORRECTION", command.correction(), command.sourceLine(), "RECEIPT_CORRECTION");
        var state = remaining.signum() == 0 ? State.EMPTY : State.KNOWN;
        var effect = new InventoryValuation.Effect(remaining, value, state, amount.negate(),
                InventoryValuation.unitCost(amount, command.quantity()));
        String payload = hash(key, original.operation(), decimal(command.quantity()), command.reason(),
                command.requester(), command.reviewer());
        if (!append(source, key, command.quantity().negate(), ZERO, effect.carryingDelta(), effect.unitCost(),
                "ORIGINAL_RECEIPT", state, payload, command.reason(), command.requester(), command.reviewer(),
                effectiveAt, original.operation())) {
            throw new ConflictException("This receipt compensation already has a journal effect");
        }
        recordMovement(key, source, pool, command.quantity().negate(), effect, command.reason(),
                command.requester(), command.reviewer());
        return new CompensationResult(source.operationId(), null);
    }

    boolean reserve(Key key, Source source, BigDecimal delta, UUID actor) {
        return reserve(key, source, delta, actor, false);
    }

    boolean reserve(Key key, Source source, BigDecimal delta, UUID actor, boolean requiresKnownValue) {
        String hash = hash(key, decimal(delta));
        Pool pool = lock(key);
        UUID operation = source.operationId();
        if (replay(operation, hash) != null) return false;
        if (requiresKnownValue && pool.state() != State.KNOWN) {
            throw new ConflictException("Transfer reservation requires complete approved carrying value");
        }
        BigDecimal reserved = pool.reserved().add(delta);
        if (reserved.signum() < 0 || reserved.compareTo(pool.quantity()) > 0) {
            throw new ConflictException("Insufficient available stock or reservation to apply this change");
        }
        if (!append(source, key, ZERO, delta, null, null, "RESERVATION_ONLY", pool.state(), hash,
                source.type().equals("TRANSFER_RESERVATION") ? "Transfer line reservation" : "Sales order reservation",
                actor, null, null)) {
            requireReplay(operation, hash);
            return false;
        }
        jdbc.update("""
                UPDATE stock_balances SET reserved_qty=?, updated_at=now(), version=version+1 WHERE id=?
                """, reserved, pool.id());
        return true;
    }

    void open(Key key, Source source, BigDecimal expectedQuantity, BigDecimal expectedReserved, BigDecimal value,
              Instant cutoff, String evidence, UUID requester, UUID reviewer) {
        BigDecimal knownValue = InventoryValuation.checkedValue(value);
        Pool pool = lock(key);
        String hash = hash(key, decimal(expectedQuantity), decimal(expectedReserved), decimal(knownValue), cutoff, evidence);
        if (replay(source.operationId(), hash) != null) return;
        if (pool.state() != State.PENDING_OPENING || pool.quantity().signum() <= 0
                || pool.quantity().compareTo(expectedQuantity) != 0 || pool.reserved().compareTo(expectedReserved) != 0) {
            throw new ConflictException("The pending opening quantity or reservation has changed");
        }
        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT CAST(? AS timestamptz) > transaction_timestamp() OR EXISTS (
                    SELECT FROM stock_movements WHERE warehouse_id=? AND product_id=? AND created_at > ?)
                """, Boolean.class, time(cutoff), key.warehouse(), key.product(), time(cutoff)))) {
            throw new ConflictException("The opening cutoff does not cover the recorded inventory history");
        }
        BigDecimal cost = InventoryValuation.unitCost(knownValue, expectedQuantity);
        if (!append(source, key, ZERO, ZERO, knownValue, cost, "APPROVED_OPENING", State.KNOWN, hash,
                evidence, requester, reviewer, cutoff)) {
            requireReplay(source.operationId(), hash);
            return;
        }
        update(pool, pool.quantity(), pool.reserved(), knownValue, State.KNOWN, cutoff);
    }

    private Pool lock(Key key) {
        lockPoolKey(key);
        // A conflicting INSERT waits even when the stock key has never had a balance row.
        jdbc.update("""
                INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,updated_at,valuation_state,known_value)
                VALUES (?,?,?,0,now(),'EMPTY',0) ON CONFLICT (product_id,warehouse_id) DO NOTHING
                """, UUID.randomUUID(), key.product(), key.warehouse());
        return jdbc.queryForObject("""
                SELECT id,quantity,reserved_qty,known_value,valuation_state,valuation_cutoff FROM stock_balances
                WHERE product_id=? AND warehouse_id=? FOR UPDATE
                """, InventoryPosting::readPool, key.product(), key.warehouse());
    }

    String adjustmentVersion(Key key) {
        lockPoolKey(key);
        return jdbc.queryForList("""
                SELECT xmin::text FROM stock_balances WHERE product_id=? AND warehouse_id=? FOR UPDATE
                """, String.class, key.product(), key.warehouse()).stream().findFirst().orElse("ABSENT");
    }

    private void lockPoolKey(Key key) {
        // Serialize reviewed observations of absent balances without creating balances during a request.
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?,0))", rs -> {},
                "inventory-pool/" + key.warehouse() + "/" + key.product());
    }

    private static Pool readPool(ResultSet rs, int row) throws SQLException {
        OffsetDateTime cutoff = rs.getObject("valuation_cutoff", OffsetDateTime.class);
        return new Pool(rs.getObject("id", UUID.class), rs.getBigDecimal("quantity"), rs.getBigDecimal("reserved_qty"),
                rs.getBigDecimal("known_value"), State.valueOf(rs.getString("valuation_state")),
                cutoff == null ? null : cutoff.toInstant());
    }

    private void requireCurrentCutoff(Pool pool) {
        if (pool.cutoff() != null && Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT transaction_timestamp() < ?", Boolean.class, time(pool.cutoff())))) {
            throw new ConflictException("Posting precedes the approved inventory cutoff");
        }
    }

    private void update(Pool pool, BigDecimal quantity, BigDecimal reserved, BigDecimal value, State state, Instant cutoff) {
        BigDecimal cost = state == State.KNOWN ? InventoryValuation.unitCost(value, quantity) : null;
        BigDecimal legacy = legacyCost(cost);
        jdbc.update("""
                UPDATE stock_balances SET quantity=?, reserved_qty=?, known_value=?, valuation_state=?,
                    valuation_cutoff=?, avg_cost=coalesce(?,0), avg_cost_known=?, version=version+1, updated_at=now()
                WHERE id=?
                """, quantity, reserved, value, state.name(), time(cutoff), legacy, legacy != null, pool.id());
    }

    private boolean append(Source source, Key key, BigDecimal quantity, BigDecimal reserved, BigDecimal value,
                           BigDecimal cost, String provenance, State state, String hash, String reason, UUID requester,
                           UUID reviewer, Instant effectiveAt) {
        return append(source, key, quantity, reserved, value, cost, provenance, state, hash, reason,
                requester, reviewer, effectiveAt, null);
    }

    private boolean append(Source source, Key key, BigDecimal quantity, BigDecimal reserved, BigDecimal value,
                           BigDecimal cost, String provenance, State state, String hash, String reason, UUID requester,
                           UUID reviewer, Instant effectiveAt, UUID compensates) {
        return jdbc.update("""
                INSERT INTO inventory_operations(id,source_type,source_id,source_line_id,event,product_id,warehouse_id,
                    quantity_delta,reservation_delta,carrying_value_delta,unit_cost,cost_provenance,valuation_state,
                    payload_hash,reason,requester_id,reviewer_id,effective_at,compensates_id)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,coalesce(?,transaction_timestamp()),?) ON CONFLICT DO NOTHING
                """, source.operationId(), source.type(), source.document(), source.line(), source.event(),
                key.product(), key.warehouse(), quantity, reserved, value, cost, provenance, state.name(), hash,
                reason, requester, reviewer, time(effectiveAt), compensates) == 1;
    }

    private Result replay(UUID id, String hash) {
        return jdbc.query("""
                SELECT o.payload_hash,o.carrying_value_delta,o.unit_cost,m.id AS movement_id
                FROM inventory_operations o LEFT JOIN stock_movements m ON m.operation_id=o.id WHERE o.id=?
                """, (rs, row) -> {
            if (!hash.equals(rs.getString("payload_hash"))) {
                throw new ConflictException("Inventory operation was already used for different posting data");
            }
            return new Result(id, rs.getObject("movement_id", UUID.class), rs.getBigDecimal("carrying_value_delta"),
                    rs.getBigDecimal("unit_cost"));
        }, id).stream().findFirst().orElse(null);
    }

    private Result requireReplay(UUID id, String hash) {
        Result result = replay(id, hash);
        if (result == null) throw new ConflictException("Inventory source event has already been posted");
        return result;
    }

    static BigDecimal legacyCost(BigDecimal cost) {
        if (cost == null) return null;
        BigDecimal rounded = cost.setScale(4, RoundingMode.HALF_UP);
        return rounded.precision() > 14 ? null : rounded;
    }

    private static String decimal(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    private static OffsetDateTime time(Instant value) {
        return value == null ? null : value.atOffset(ZoneOffset.UTC);
    }

    private static String hash(Key key, Object... values) {
        try {
            var sha = MessageDigest.getInstance("SHA-256");
            sha.update(key.toString().getBytes(StandardCharsets.UTF_8));
            for (Object value : values) {
                String text = Objects.toString(value, "");
                String field = value == null ? "-1:" : text.length() + ":" + text;
                sha.update(field.getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(sha.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
