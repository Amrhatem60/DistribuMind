package com.distribumind.modules.notifications.application.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class StockNotificationJob {
    private final JdbcTemplate jdbc;

    public StockNotificationJob(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Scheduled(fixedDelayString = "${phase-e.stock-alert-delay-ms:60000}",
               initialDelayString = "${phase-e.stock-alert-initial-delay-ms:60000}")
    @Transactional
    public void publish() {
        if (!Boolean.TRUE.equals(jdbc.queryForObject("SELECT pg_try_advisory_xact_lock(8464501)", Boolean.class))) return;
        jdbc.update("""
                WITH eligible AS (
                    SELECT DISTINCT a.user_id, h.product_id, h.warehouse_id, h.status, h.sku, h.warehouse_name
                    FROM inventory_stock_health h JOIN warehouses w ON w.id = h.warehouse_id AND w.operational_active
                    JOIN current_warehouse_assignments a ON a.warehouse_id = h.warehouse_id
                    JOIN user_roles ur ON ur.user_id = a.user_id JOIN roles r ON r.id = ur.role_id AND r.name = 'WAREHOUSE'
                    WHERE h.status IN ('LOW_STOCK','OUT_OF_STOCK','FULLY_RESERVED')
                ), ended AS (
                    DELETE FROM stock_notification_state s WHERE NOT EXISTS (
                        SELECT 1 FROM eligible e WHERE (e.user_id,e.product_id,e.warehouse_id) =
                            (s.user_id,s.product_id,s.warehouse_id))
                ), changed AS (
                    INSERT INTO stock_notification_state(user_id,product_id,warehouse_id,severity)
                    SELECT user_id,product_id,warehouse_id,status FROM eligible
                    ON CONFLICT (user_id,product_id,warehouse_id) DO UPDATE SET severity = EXCLUDED.severity
                    WHERE stock_notification_state.severity <> EXCLUDED.severity
                    RETURNING user_id,product_id,warehouse_id
                )
                INSERT INTO notifications(id,user_id,type,title,message,priority)
                SELECT gen_random_uuid(),e.user_id,e.status,
                       CASE e.status WHEN 'FULLY_RESERVED' THEN 'Stock fully reserved'
                                     WHEN 'OUT_OF_STOCK' THEN 'Out of stock' ELSE 'Low stock' END,
                       e.sku || ' at ' || e.warehouse_name,
                       CASE WHEN e.status = 'LOW_STOCK' THEN 'NORMAL' ELSE 'HIGH' END
                FROM changed c JOIN eligible e USING (user_id,product_id,warehouse_id)
                """);
    }
}
