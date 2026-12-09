// package com.distribumind.modules.analytics.application.service;

// import com.distribumind.modules.analytics.presentation.dto.InventoryAnalyticsDtos.*;
// import org.springframework.jdbc.core.JdbcTemplate;
// import org.springframework.stereotype.Service;
// import org.springframework.transaction.annotation.Transactional;
// import java.math.BigDecimal;
// import java.math.RoundingMode;
// import java.sql.Date;
// import java.time.LocalDate;
// import java.util.*;

// @Service
// public class InventoryAnalyticsService {
//  private final JdbcTemplate jdbc;
//  public InventoryAnalyticsService(JdbcTemplate jdbc){this.jdbc=jdbc;}

//  @Transactional(readOnly=true)
//  public TurnoverMetric inventoryTurnover(LocalDate from,LocalDate to){
//   validate(from,to);
//   // The current schema does not retain inventory valuation snapshots or cost of goods sold.
//   return new TurnoverMetric("INVENTORY_TURNOVER",null,"UNDEFINED",
//    "COGS / average inventory value",
//    "Cannot be calculated from the current Backend 2 data: posted COGS and historical average inventory valuation are not available. Finance/valuation integration is required.",from,to);
//  }

//  @Transactional(readOnly=true)
//  public List<StockoutFrequencyRow> stockoutFrequency(LocalDate from,LocalDate to,UUID warehouseId){
//   validate(from,to);
//   return jdbc.query("""
//    WITH running AS (
//     SELECT sm.product_id,sm.warehouse_id,sm.movement_type,sm.quantity_delta,sm.created_at,
//       SUM(sm.quantity_delta) OVER(PARTITION BY sm.product_id,sm.warehouse_id ORDER BY sm.created_at,sm.id ROWS UNBOUNDED PRECEDING) balance_after
//     FROM stock_movements sm
//     WHERE sm.created_at < (?::date + INTERVAL '1 day')
//       AND (CAST(? AS UUID) IS NULL OR sm.warehouse_id=?)
//    ), depletion AS (
//     SELECT product_id,warehouse_id,COUNT(*) event_count FROM running
//     WHERE created_at >= ?::date AND movement_type IN ('ISSUE_OUT','ADJUSTMENT_OUT','TRANSFER_OUT') AND balance_after=0
//     GROUP BY product_id,warehouse_id
//    )
//    SELECT d.product_id,p.name product_name,d.warehouse_id,w.name warehouse_name,d.event_count
//    FROM depletion d JOIN products p ON p.id=d.product_id JOIN warehouses w ON w.id=d.warehouse_id
//    ORDER BY d.event_count DESC,p.name,w.name
//    """,(rs,n)->new StockoutFrequencyRow(rs.getObject("product_id",UUID.class),rs.getString("product_name"),
//     rs.getObject("warehouse_id",UUID.class),rs.getString("warehouse_name"),rs.getLong("event_count"),
//     "Proxy only: count of outbound movements that leave the running stock balance at zero; not recorded failed stockout attempts.",from,to),
//     Date.valueOf(to),warehouseId,warehouseId,Date.valueOf(from));
//  }

//  @Transactional(readOnly=true)
//  public List<ForecastActualRow> forecastVsActual(LocalDate from,LocalDate to,UUID warehouseId){
//   validate(from,to);
//   int days=Math.toIntExact(java.time.temporal.ChronoUnit.DAYS.between(from,to)+1);
//   LocalDate previousFrom=from.minusDays(days);
//   LocalDate previousTo=from.minusDays(1);
//   return jdbc.query("""
//    WITH actuals AS (
//     SELECT sm.product_id,sm.warehouse_id,SUM(ABS(sm.quantity_delta)) actual_demand
//     FROM stock_movements sm WHERE sm.movement_type='ISSUE_OUT'
//       AND sm.created_at>=?::date AND sm.created_at < (?::date + INTERVAL '1 day')
//       AND (CAST(? AS UUID) IS NULL OR sm.warehouse_id=?) GROUP BY sm.product_id,sm.warehouse_id
//    ), prior AS (
//     SELECT sm.product_id,sm.warehouse_id,SUM(ABS(sm.quantity_delta)) prior_demand
//     FROM stock_movements sm WHERE sm.movement_type='ISSUE_OUT'
//       AND sm.created_at>=?::date AND sm.created_at < (?::date + INTERVAL '1 day')
//       AND (CAST(? AS UUID) IS NULL OR sm.warehouse_id=?) GROUP BY sm.product_id,sm.warehouse_id
//    )
//    SELECT a.product_id,p.name product_name,a.warehouse_id,w.name warehouse_name,a.actual_demand,
//      COALESCE(pr.prior_demand,0) prior_demand
//    FROM actuals a JOIN products p ON p.id=a.product_id JOIN warehouses w ON w.id=a.warehouse_id
//    LEFT JOIN prior pr ON pr.product_id=a.product_id AND pr.warehouse_id=a.warehouse_id
//    ORDER BY p.name,w.name
//    """,(rs,n)->{
//     BigDecimal actual=rs.getBigDecimal("actual_demand");
//     BigDecimal priorDemand=rs.getBigDecimal("prior_demand");
//     BigDecimal forecast=priorDemand.divide(BigDecimal.valueOf(days),3,RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(days)).setScale(3,RoundingMode.HALF_UP);
//     return new ForecastActualRow(rs.getObject("product_id",UUID.class),rs.getString("product_name"),rs.getObject("warehouse_id",UUID.class),
//       rs.getString("warehouse_name"),forecast,actual,actual.subtract(forecast).setScale(3,RoundingMode.HALF_UP),from,to,
//       "Forecast = total ISSUE_OUT demand in the immediately preceding equal-length period; actual = ISSUE_OUT in selected period. Both are demand proxies, not sales records.");
//    },Date.valueOf(from),Date.valueOf(to),warehouseId,warehouseId,Date.valueOf(previousFrom),Date.valueOf(previousTo),warehouseId,warehouseId);
//  }
//  private void validate(LocalDate from,LocalDate to){if(from==null||to==null||to.isBefore(from))throw new IllegalArgumentException("Valid from and to dates are required");}
// }
























package com.distribumind.modules.analytics.application.service;
import com.distribumind.modules.warehouses.application.service.WarehouseAccess;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.distribumind.modules.analytics.presentation.dto.InventoryAnalyticsDtos.*;
import com.distribumind.modules.analytics.presentation.dto.InventoryAnalyticsDtos.ForecastActualRow;
import com.distribumind.modules.analytics.presentation.dto.InventoryAnalyticsDtos.StockoutFrequencyRow;
import com.distribumind.modules.analytics.presentation.dto.InventoryAnalyticsDtos.TurnoverMetric;

@Service
public class InventoryAnalyticsService {
    private final WarehouseAccess access;

    private final JdbcTemplate jdbc;

    public InventoryAnalyticsService(WarehouseAccess access, JdbcTemplate jdbc) {
        this.access = access;
        this.jdbc = jdbc;
    }

    /**
     * Inventory Turnover cannot currently be calculated because
     * historical inventory valuation and posted COGS are unavailable.
     */
    @Transactional(readOnly = true)
    public TurnoverMetric inventoryTurnover(LocalDate from, LocalDate to) {

        validate(from, to);

        return new TurnoverMetric(
                "INVENTORY_TURNOVER",
                null,
                "UNDEFINED",
                "COGS / Average Inventory Value",
                "Cannot be calculated using the currently available data. "
                        + "Posted COGS and historical inventory valuation "
                        + "are required. Finance/valuation integration is needed.",
                from,
                to
        );
    }

    /**
     * Calculates inferred stock depletion events per product and warehouse.
     *
     * An event occurs when an outbound movement changes stock
     * from a positive balance to zero or a negative balance.
     */
    @Transactional(readOnly = true)
    public List<StockoutFrequencyRow> stockoutFrequency(
            LocalDate from,
            LocalDate to,
            UUID warehouseId
    ) {

        validate(from, to);

        return jdbc.query("""
                WITH running AS (
                    SELECT
                        sm.product_id,
                        sm.warehouse_id,
                        sm.movement_type,
                        sm.quantity_delta,
                        sm.created_at,
                        sm.id,

                        SUM(sm.quantity_delta) OVER (
                            PARTITION BY sm.product_id, sm.warehouse_id
                            ORDER BY sm.created_at, sm.id
                            ROWS BETWEEN UNBOUNDED PRECEDING
                            AND CURRENT ROW
                        ) AS balance_after

                    FROM stock_movements sm

                    WHERE sm.created_at < (?::date + INTERVAL '1 day')
                      AND (
                          CAST(? AS UUID) IS NULL
                          OR sm.warehouse_id = ?
                      ) AND (? OR EXISTS (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=sm.warehouse_id))
                ),

                depletion AS (
                    SELECT
                        product_id,
                        warehouse_id,
                        COUNT(*) AS event_count

                    FROM running

                    WHERE created_at >= ?::date

                      AND movement_type IN (
                          'ISSUE_OUT',
                          'ADJUSTMENT_OUT',
                          'TRANSFER_OUT'
                      )

                      AND quantity_delta < 0

                      AND (balance_after - quantity_delta) > 0

                      AND balance_after <= 0

                    GROUP BY product_id, warehouse_id
                )

                SELECT
                    d.product_id,
                    p.name AS product_name,
                    d.warehouse_id,
                    w.name AS warehouse_name,
                    d.event_count

                FROM depletion d

                JOIN products p
                    ON p.id = d.product_id

                JOIN warehouses w
                    ON w.id = d.warehouse_id

                ORDER BY
                    d.event_count DESC,
                    p.name,
                    w.name
                """,

                (rs, rowNum) -> new StockoutFrequencyRow(
                        rs.getObject("product_id", UUID.class),
                        rs.getString("product_name"),
                        rs.getObject("warehouse_id", UUID.class),
                        rs.getString("warehouse_name"),
                        rs.getLong("event_count"),
                        "Inferred stock depletion events based on outbound "
                                + "movements changing a positive stock balance "
                                + "to zero or below. This does not represent "
                                + "recorded failed customer orders.",
                        from,
                        to
                ),

                Date.valueOf(to),
                warehouseId,
                warehouseId,access.oversight(),access.actor(),
                Date.valueOf(from)
        );
    }

    /**
     * Compares actual demand with a simple historical baseline forecast.
     *
     * Forecast = total ISSUE_OUT demand in the immediately preceding
     * equal-length period.
     */
    @Transactional(readOnly = true)
    public List<ForecastActualRow> forecastVsActual(
            LocalDate from,
            LocalDate to,
            UUID warehouseId
    ) {

        validate(from, to);

        int days = Math.toIntExact(
                ChronoUnit.DAYS.between(from, to) + 1
        );

        LocalDate previousFrom = from.minusDays(days);
        LocalDate previousTo = from.minusDays(1);

        return jdbc.query("""
                WITH actuals AS (

                    SELECT
                        sm.product_id,
                        sm.warehouse_id,
                        SUM(ABS(sm.quantity_delta)) AS actual_demand

                    FROM stock_movements sm

                    WHERE sm.movement_type = 'ISSUE_OUT'

                      AND sm.created_at >= ?::date

                      AND sm.created_at < (?::date + INTERVAL '1 day')

                      AND (
                          CAST(? AS UUID) IS NULL
                          OR sm.warehouse_id = ?
                      ) AND (? OR EXISTS (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=sm.warehouse_id))

                    GROUP BY
                        sm.product_id,
                        sm.warehouse_id
                ),

                prior AS (

                    SELECT
                        sm.product_id,
                        sm.warehouse_id,
                        SUM(ABS(sm.quantity_delta)) AS prior_demand

                    FROM stock_movements sm

                    WHERE sm.movement_type = 'ISSUE_OUT'

                      AND sm.created_at >= ?::date

                      AND sm.created_at < (?::date + INTERVAL '1 day')

                      AND (
                          CAST(? AS UUID) IS NULL
                          OR sm.warehouse_id = ?
                      ) AND (? OR EXISTS (SELECT 1 FROM current_warehouse_assignments a WHERE a.user_id=? AND a.warehouse_id=sm.warehouse_id))

                    GROUP BY
                        sm.product_id,
                        sm.warehouse_id
                ),

                all_products AS (

                    SELECT product_id, warehouse_id
                    FROM actuals

                    UNION

                    SELECT product_id, warehouse_id
                    FROM prior
                )

                SELECT
                    k.product_id,
                    p.name AS product_name,
                    k.warehouse_id,
                    w.name AS warehouse_name,

                    COALESCE(pr.prior_demand, 0) AS prior_demand,

                    COALESCE(a.actual_demand, 0) AS actual_demand

                FROM all_products k

                JOIN products p
                    ON p.id = k.product_id

                JOIN warehouses w
                    ON w.id = k.warehouse_id

                LEFT JOIN actuals a
                    ON a.product_id = k.product_id
                    AND a.warehouse_id = k.warehouse_id

                LEFT JOIN prior pr
                    ON pr.product_id = k.product_id
                    AND pr.warehouse_id = k.warehouse_id

                ORDER BY
                    p.name,
                    w.name
                """,

                (rs, rowNum) -> {

                    BigDecimal actual = rs.getBigDecimal("actual_demand");

                    BigDecimal forecast = rs.getBigDecimal("prior_demand");

                    BigDecimal variance = actual.subtract(forecast)
                            .setScale(3, RoundingMode.HALF_UP);

                    return new ForecastActualRow(

                            rs.getObject("product_id", UUID.class),

                            rs.getString("product_name"),

                            rs.getObject("warehouse_id", UUID.class),

                            rs.getString("warehouse_name"),

                            forecast.setScale(3, RoundingMode.HALF_UP),

                            actual.setScale(3, RoundingMode.HALF_UP),

                            variance,

                            from,

                            to,

                            "Forecast = total ISSUE_OUT demand in the "
                                    + "immediately preceding equal-length period. "
                                    + "Actual = ISSUE_OUT demand in the selected "
                                    + "period. This is a historical baseline, "
                                    + "not an advanced predictive forecast."
                    );
                },

                Date.valueOf(from),
                Date.valueOf(to),
                warehouseId,
                warehouseId,access.oversight(),access.actor(),

                Date.valueOf(previousFrom),
                Date.valueOf(previousTo),
                warehouseId,
                warehouseId,access.oversight(),access.actor()
        );
    }

    /**
     * Validates the requested date range.
     */
    private void validate(LocalDate from, LocalDate to) {

        if (from == null || to == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Both from and to dates are required."
            );
        }

        if (to.isBefore(from)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "The 'to' date must not be before the 'from' date."
            );
        }
    }
}




