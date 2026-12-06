package com.distribumind.modules.pricing.infrastructure.persistence;

import static com.distribumind.modules.pricing.presentation.dto.PriceListDtos.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class PriceListRepository {
    private static final RowMapper<PriceList> LIST = (rs, row) -> new PriceList(
            rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("currency_code"),
            rs.getObject("customer_id", UUID.class), rs.getObject("valid_from", LocalDate.class),
            rs.getObject("valid_to", LocalDate.class), rs.getBoolean("is_active"));

    private final JdbcTemplate jdbc;

    public PriceListRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void lockWrites() {
        // Serialize overlap checks with tier and list changes for this small configuration table.
        jdbc.execute("LOCK TABLE price_lists IN SHARE ROW EXCLUSIVE MODE");
    }

    public Optional<PriceList> find(UUID id) {
        return jdbc.query("SELECT * FROM price_lists WHERE id = ?", LIST, id).stream().findFirst();
    }

    public List<PriceList> list(boolean scoped, UUID customerId) {
        return jdbc.query("""
                SELECT * FROM price_lists
                WHERE (NOT ? OR customer_id IS NULL OR customer_id = ?)
                ORDER BY name, id
                """, LIST, scoped, customerId);
    }

    public List<TierRequest> items(UUID id) {
        return jdbc.query("""
                SELECT product_id, min_qty, unit_price FROM price_list_items
                WHERE price_list_id = ? ORDER BY product_id, min_qty
                """, (rs, row) -> new TierRequest(rs.getObject("product_id", UUID.class),
                rs.getBigDecimal("min_qty"), rs.getBigDecimal("unit_price")), id);
    }

    public void create(UUID id, ListRequest request) {
        jdbc.update("""
                INSERT INTO price_lists (id, name, customer_id, valid_from, valid_to, is_active)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, request.name().strip(), request.customerId(), request.validFrom(),
                request.validTo(), request.active());
    }

    public void update(UUID id, ListRequest request) {
        jdbc.update("""
                UPDATE price_lists SET name = ?, customer_id = ?, valid_from = ?, valid_to = ?, is_active = ?
                WHERE id = ?
                """, request.name().strip(), request.customerId(), request.validFrom(),
                request.validTo(), request.active(), id);
    }

    public void replaceItems(UUID id, List<TierRequest> tiers) {
        jdbc.update("DELETE FROM price_list_items WHERE price_list_id = ?", id);
        tiers.forEach(tier -> addItem(id, tier));
    }

    public void addItem(UUID id, TierRequest tier) {
        jdbc.update("""
                INSERT INTO price_list_items (price_list_id, product_id, min_qty, unit_price)
                VALUES (?, ?, ?, ?)
                """, id, tier.productId(), tier.minQty(), tier.unitPrice());
    }

    public boolean hasOverlap(UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM price_lists selected
                    JOIN price_list_items tier ON tier.price_list_id = selected.id
                    JOIN price_list_items other_tier ON other_tier.product_id = tier.product_id
                    JOIN price_lists other ON other.id = other_tier.price_list_id
                    WHERE selected.id = ? AND other.id <> selected.id
                      AND selected.is_active AND other.is_active
                      AND other.customer_id IS NOT DISTINCT FROM selected.customer_id
                      AND daterange(selected.valid_from, selected.valid_to, '[]')
                          && daterange(other.valid_from, other.valid_to, '[]')
                )
                """, Boolean.class, id));
    }

    public List<Quote> quotes(UUID customerId, UUID productId, BigDecimal quantity, LocalDate date) {
        return jdbc.query("""
                SELECT DISTINCT ON (pl.id) pl.id, pl.name, pl.currency_code, pl.customer_id,
                    tier.min_qty, tier.unit_price
                FROM price_lists pl JOIN price_list_items tier ON tier.price_list_id = pl.id
                WHERE pl.is_active AND (pl.customer_id IS NULL OR pl.customer_id = ?)
                  AND (pl.valid_from IS NULL OR pl.valid_from <= ?)
                  AND (pl.valid_to IS NULL OR pl.valid_to >= ?)
                  AND tier.product_id = ? AND tier.min_qty <= ?
                ORDER BY pl.id, tier.min_qty DESC
                """, (rs, row) -> new Quote(rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getString("currency_code"), rs.getObject("customer_id") != null,
                rs.getBigDecimal("min_qty"), rs.getBigDecimal("unit_price")),
                customerId, date, date, productId, quantity);
    }
}
