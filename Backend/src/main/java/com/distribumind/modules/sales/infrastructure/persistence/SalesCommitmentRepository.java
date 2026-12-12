package com.distribumind.modules.sales.infrastructure.persistence;

import com.distribumind.modules.sales.api.SalesCommitmentReader;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SalesCommitmentRepository implements SalesCommitmentReader {
    private final JdbcTemplate jdbc;

    public SalesCommitmentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Commitment> confirmedForCustomer(UUID customerId) {
        return jdbc.query("""
                SELECT sale.id, sale.total_amount-COALESCE(closed.cancelled_net,0) AS total_amount,
                       LEAST(COALESCE(committed.prepaid_amount,0),sale.total_amount-COALESCE(closed.cancelled_net,0)) AS prepaid
                FROM sales_orders sale LEFT JOIN sales_commercial_commitments committed ON committed.sales_order_id=sale.id
                LEFT JOIN sales_remainder_closures closed ON closed.sales_order_id=sale.id
                WHERE sale.customer_id = ? AND sale.status IN ('CONFIRMED', 'PARTIALLY_FULFILLED', 'FULFILLED', 'SHORT_CLOSED')
                """, (rs, row) -> new Commitment(rs.getObject("id", UUID.class),
                rs.getBigDecimal("total_amount"), rs.getBigDecimal("prepaid")), customerId);
    }
}
