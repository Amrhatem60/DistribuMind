package com.distribumind.modules.sales.infrastructure.persistence;

import com.distribumind.modules.sales.api.SalesBilling;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SalesBillingRepository implements SalesBilling {
    private final JdbcTemplate jdbc;
    private final SalesOrderRepository orders;
    private final SalesCommercialRepository commercial;

    public SalesBillingRepository(JdbcTemplate jdbc, SalesOrderRepository orders, SalesCommercialRepository commercial) {
        this.jdbc = jdbc;
        this.orders = orders;
        this.commercial = commercial;
    }

    @Override
    public BillingOrder read(UUID orderId, boolean lock) {
        var order = orders.find(orderId, lock).orElseThrow(() -> new NotFoundException("Sales order not found"));
        return new BillingOrder(order.customerId(), commercial.terms(orderId).orElse(null), jdbc.query("""
                SELECT item.id, item.fulfilment_id, item.sales_order_item_id, item.product_id, item.quantity,
                    item.fulfilled_before, line.quantity AS ordered_qty, line.unit_price, line.line_total, line.discount,
                    coalesce(op.unit_cost,item.unit_cost) AS unit_cost,
                    -op.carrying_value_delta AS captured_value
                FROM fulfilment_items item JOIN fulfilments fulfilment ON fulfilment.id = item.fulfilment_id
                JOIN sales_order_items line ON line.id = item.sales_order_item_id
                LEFT JOIN inventory_operations op ON op.id=item.inventory_operation_id
                WHERE fulfilment.sales_order_id = ? AND fulfilment.status = 'POSTED'
                ORDER BY line.id, item.fulfilled_before, item.id
                """, (rs, row) -> new BillableLine(rs.getObject("id", UUID.class),
                rs.getObject("fulfilment_id", UUID.class), rs.getObject("sales_order_item_id", UUID.class),
                rs.getObject("product_id", UUID.class), rs.getBigDecimal("quantity"),
                rs.getBigDecimal("fulfilled_before"), rs.getBigDecimal("ordered_qty"),
                rs.getBigDecimal("unit_price"), rs.getBigDecimal("line_total"), rs.getBigDecimal("discount"),
                rs.getBigDecimal("unit_cost"), rs.getBigDecimal("captured_value")), orderId));
    }

    @Override
    public boolean delivered(UUID fulfilment) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM delivery_stops stop
                    JOIN sales_shipments shipment ON shipment.id=stop.sales_shipment_id
                    JOIN fulfilments issue ON issue.id=stop.fulfilment_id
                    WHERE issue.id=? AND shipment.id=issue.id AND shipment.sales_order_id=issue.sales_order_id
                      AND stop.sales_order_id=issue.sales_order_id AND shipment.status='DELIVERED'
                      AND stop.status='DELIVERED' AND stop.delivered_at IS NOT NULL
                      AND btrim(COALESCE(stop.proof_reference,''))<>'')
                """, Boolean.class, fulfilment));
    }

    @Override
    public void lockItems(UUID orderId) {
        jdbc.queryForList("""
                SELECT id FROM sales_order_items WHERE sales_order_id=? ORDER BY product_id,id FOR UPDATE
                """, UUID.class, orderId);
    }

    @Override
    public void applyInvoicedQuantity(UUID orderItemId, BigDecimal delta) {
        int changed = jdbc.update("""
                UPDATE sales_order_items SET invoiced_qty = invoiced_qty + ?
                WHERE id = ? AND invoiced_qty + ? BETWEEN 0 AND fulfilled_qty
                """, delta, orderItemId, delta);
        if (changed != 1) throw new ConflictException("Invoiced quantity must stay within fulfilled quantity");
    }

    @Override
    public void markReturned(UUID orderItemId, BigDecimal quantity) {
        int changed = jdbc.update("""
                UPDATE sales_order_items SET returned_qty = returned_qty + ?
                WHERE id = ? AND returned_qty + ? <= invoiced_qty
                """, quantity, orderItemId, quantity);
        if (changed != 1) throw new ConflictException("Returned quantity exceeds invoiced quantity");
    }
}
