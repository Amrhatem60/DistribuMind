package com.distribumind.modules.inventory.presentation.controller;

import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory/stock-health")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','FINANCE','PURCHASING','WAREHOUSE','SUPER_ADMIN')")
public class StockHealthController {
    private final JdbcTemplate jdbc;
    private final WarehouseAccess access;

    public StockHealthController(JdbcTemplate jdbc, WarehouseAccess access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    public record Row(UUID productId, String sku, String productName, UUID warehouseId, String warehouseName,
                      String unit, BigDecimal quantity, BigDecimal reservedQuantity, BigDecimal availableQuantity,
                      BigDecimal reorderLevel, String status) {}

    @GetMapping
    public List<Row> list(@RequestParam(required = false) UUID productId,
                          @RequestParam(required = false) UUID warehouseId,
                          @RequestParam(required = false) String q,
                          @RequestParam(defaultValue = "false") boolean attentionOnly) {
        String search = q == null ? "" : q.strip();
        if (search.length() > 150) throw new IllegalArgumentException("Search is limited to 150 characters.");
        return jdbc.query("""
                SELECT h.* FROM inventory_stock_health h
                WHERE (CAST(? AS uuid) IS NULL OR h.product_id = ?)
                  AND (CAST(? AS uuid) IS NULL OR h.warehouse_id = ?)
                  AND (NOT ? OR h.status IN ('LOW_STOCK','OUT_OF_STOCK','FULLY_RESERVED'))
                  AND (strpos(lower(h.sku),lower(?)) > 0 OR strpos(lower(h.product_name),lower(?)) > 0
                       OR strpos(lower(h.warehouse_name),lower(?)) > 0)
                  AND (? OR EXISTS (SELECT 1 FROM current_warehouse_assignments a
                                    WHERE a.user_id = ? AND a.warehouse_id = h.warehouse_id))
                ORDER BY h.sku,h.warehouse_name,h.warehouse_id
                """, (rs, index) -> new Row(rs.getObject("product_id", UUID.class), rs.getString("sku"),
                rs.getString("product_name"), rs.getObject("warehouse_id", UUID.class), rs.getString("warehouse_name"),
                rs.getString("unit"), rs.getBigDecimal("quantity"), rs.getBigDecimal("reserved_qty"),
                rs.getBigDecimal("available"), rs.getBigDecimal("reorder_level"), rs.getString("status")),
                productId, productId, warehouseId, warehouseId, attentionOnly, search, search, search,
                access.oversight(), access.actor());
    }
}
