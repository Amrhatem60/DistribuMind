package com.distribumind.modules.planning.infrastructure.persistence.repository;

import com.distribumind.modules.planning.presentation.dto.ForecastDtos.*;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;
import com.distribumind.shared.exception.NotFoundException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ForecastHistoryRepository {
    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");
    private static final String PRODUCTS = """
            SELECT p.id, p.sku, p.name, u.code AS unit
            FROM products p JOIN units u ON u.id=p.unit_id WHERE p.status='ACTIVE'
            """;
    private static final String SCOPE = """
            SELECT w.id,w.name,w.operational_active FROM warehouses w WHERE w.active AND
              (:manager OR EXISTS (SELECT 1 FROM current_warehouse_assignments a
                 WHERE a.user_id=:actor AND a.warehouse_id=w.id))
            """;
    private static final RowMapper<Product> PRODUCT = (row, index) ->
            new Product(row.getObject("id", UUID.class), row.getString("sku"), row.getString("name"), row.getString("unit"));

    private final NamedParameterJdbcTemplate jdbc;
    private final WarehouseAccess access;

    public ForecastHistoryRepository(NamedParameterJdbcTemplate jdbc, WarehouseAccess access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    public static LocalDate asOf() {
        return LocalDate.now(CAIRO);
    }

    @Transactional(readOnly = true)
    public Options options() {
        return new Options(jdbc.query(PRODUCTS + " ORDER BY p.name,p.sku", PRODUCT),
                warehouses(scope()), asOf().minusDays(1));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Sample sample(Request request, LocalDate today) {
        var scope = scope();
        List<Warehouse> allowed = warehouses(scope);
        if (allowed.isEmpty() || (request.warehouseId() != null && allowed.stream().noneMatch(w -> w.id().equals(request.warehouseId())))) {
            throw new NotFoundException("Warehouse not found in the authorized forecasting scope.");
        }
        var args = scope.addValue("product", request.productId())
                .addValue("warehouse", request.warehouseId()).addValue("from", request.from())
                .addValue("to", request.to()).addValue("today", today)
                .addValue("throughHorizon", today.plusDays(request.horizon() - 1L));
        Product product = jdbc.query(PRODUCTS + " AND p.id=:product", args, PRODUCT).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Active product not found."));

        String base = """
                WITH allowed AS (%s), sites AS (
                  SELECT w.id,w.name,w.operational_active,b.quantity,b.reserved_qty FROM allowed w
                  LEFT JOIN stock_balances b ON b.product_id=:product AND b.warehouse_id=w.id
                  WHERE w.id=CAST(:warehouse AS uuid) OR (CAST(:warehouse AS uuid) IS NULL AND (
                    b.id IS NOT NULL OR EXISTS (SELECT 1 FROM stock_movements m
                      WHERE m.product_id=:product AND m.warehouse_id=w.id AND m.created_at < now())
                  ))
                )
                """.formatted(SCOPE);
        List<Warehouse> used = jdbc.query(base + " SELECT id,name FROM sites ORDER BY name,id", args,
                (row, i) -> new Warehouse(row.getObject("id", UUID.class), row.getString("name")));
        Stock stock = jdbc.queryForObject(base + """
                SELECT CASE WHEN count(quantity)=count(*) THEN sum(quantity) END AS on_hand,
                       CASE WHEN count(quantity)=count(*) THEN sum(reserved_qty) END AS reserved,
                       CASE WHEN count(quantity) FILTER (WHERE operational_active)=count(*)
                            THEN sum(quantity-reserved_qty) END AS available,
                       count(quantity) AS balances, count(*) AS sites FROM sites
                """, args, (row, i) -> new Stock(row.getBigDecimal("on_hand"), row.getBigDecimal("reserved"),
                row.getBigDecimal("available"), row.getInt("balances"), row.getInt("sites")));

        var days = jdbc.query(base + """
                , daily AS (
                  SELECT m.warehouse_id,(m.created_at AT TIME ZONE 'Africa/Cairo')::date AS day,
                         sum(m.quantity_delta) AS delta,
                         sum(-m.quantity_delta) FILTER (WHERE m.movement_type='ISSUE_OUT'
                            AND m.reference_type='SALES_FULFILMENT' AND m.quantity_delta<0) AS issued
                  FROM stock_movements m JOIN sites s ON s.id=m.warehouse_id
                  WHERE m.product_id=:product AND m.created_at < now()
                  GROUP BY 1,2
                ), trail AS (
                  SELECT *,sum(delta) OVER (PARTITION BY warehouse_id ORDER BY day) AS closing FROM daily
                ), profile AS (
                  SELECT warehouse_id,min(day) AS starts,sum(delta) AS net,min(closing) AS low
                  FROM trail GROUP BY warehouse_id
                ), calendar AS (
                  SELECT CAST(g.day AS date) AS day
                  FROM generate_series(CAST(:from AS date)::timestamp,CAST(:to AS date)::timestamp,
                       interval '1 day') g(day)
                ), site_days AS (
                  SELECT c.day,s.id,p.starts,
                         coalesce(d.issued,0) AS issued,
                         CASE WHEN p.starts<=c.day AND p.low>=0 AND p.net=s.quantity
                           THEN d.closing<=0 END AS depleted
                  FROM calendar c CROSS JOIN sites s LEFT JOIN profile p ON p.warehouse_id=s.id
                  LEFT JOIN LATERAL (
                    SELECT t.closing, CASE WHEN t.day=c.day THEN t.issued END AS issued
                    FROM trail t WHERE t.warehouse_id=s.id AND t.day<=c.day ORDER BY t.day DESC LIMIT 1
                  ) d ON true
                )
                SELECT c.day,
                    CASE WHEN count(sd.id)>0 AND count(sd.id)=count(*) FILTER (WHERE sd.starts<=c.day)
                         THEN sum(sd.issued) END AS demand,
                    coalesce(bool_or(sd.depleted),false) AS depleted,
                    count(sd.id)=0 OR count(sd.depleted)<>count(sd.id) AS depletion_unknown
                FROM calendar c LEFT JOIN site_days sd ON sd.day=c.day GROUP BY c.day ORDER BY c.day
                """, args, (row,i) -> new Day(
                new Observation(row.getString("day"), row.getBigDecimal("demand")),
                row.getBoolean("depleted"), row.getBoolean("depletion_unknown")));
        int observed = (int) days.stream().filter(d -> d.observation().quantity() != null).count();
        Quality quality = new Quality(observed, days.size() - observed,
                (int) days.stream().filter(Day::depleted).count(),
                (int) days.stream().filter(Day::depletionUnknown).count());
        var coverage = days.stream().map(d -> {
            var quantity = d.observation().quantity();
            return new DayEvidence(d.observation().date(), quantity != null, quantity != null && quantity.signum() == 0,
                    d.depleted(), d.depletionUnknown());
        }).toList();
        Commitments commitments = jdbc.queryForObject(base + """
                , demand AS (
                  SELECT coalesce(sum(greatest(i.quantity-i.fulfilled_qty,0)),0) AS open,
                         coalesce(sum(least(i.reserved_qty,greatest(i.quantity-i.fulfilled_qty,0))),0) AS reserved
                  FROM sales_order_items i JOIN sales_orders o ON o.id=i.sales_order_id
                  JOIN sites s ON s.id=o.warehouse_id
                  WHERE i.product_id=:product AND o.status IN ('CONFIRMED','PARTIALLY_FULFILLED')
                ), incoming AS (
                  SELECT coalesce(sum(greatest(b.remaining,0)),0) AS authorized,
                         coalesce(sum(greatest(b.remaining,0)) FILTER
                           (WHERE po.expected_delivery_date BETWEEN :today AND :throughHorizon),0) AS dated
                  FROM receiving_allocation_balances b JOIN receiving_plans p ON p.id=b.plan_id
                  JOIN purchase_orders po ON po.id=p.purchase_order_id
                  JOIN purchase_order_items i ON i.id=b.order_item_id JOIN sites s ON s.id=b.warehouse_id
                  WHERE i.product_id=:product AND p.state='ACTIVE' AND po.status IN ('APPROVED','PARTIALLY_RECEIVED')
                )
                SELECT demand.open,demand.reserved,demand.open-demand.reserved AS uncovered,
                       incoming.authorized,incoming.dated FROM demand CROSS JOIN incoming
                """, args, (row,i) -> new Commitments(row.getBigDecimal("open"), row.getBigDecimal("reserved"),
                row.getBigDecimal("uncovered"), row.getBigDecimal("authorized"), row.getBigDecimal("dated")));
        return new Sample(product, used, today, stock, quality, days.stream().map(Day::observation).toList(),
                coverage, commitments);
    }

    private MapSqlParameterSource scope() {
        return new MapSqlParameterSource(Map.of("manager", (access.hasRole("MANAGER") || access.hasRole("SUPER_ADMIN")), "actor", access.actor()));
    }

    private List<Warehouse> warehouses(MapSqlParameterSource scope) {
        return jdbc.query(SCOPE + " ORDER BY w.name,w.id", scope,
                (row,i) -> new Warehouse(row.getObject("id", UUID.class), row.getString("name")));
    }

    private record Day(Observation observation, boolean depleted, boolean depletionUnknown) {}
}

