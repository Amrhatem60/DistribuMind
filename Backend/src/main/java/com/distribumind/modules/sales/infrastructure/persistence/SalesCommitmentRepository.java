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
                SELECT id, total_amount FROM sales_orders
                WHERE customer_id = ? AND status IN ('CONFIRMED', 'PARTIALLY_FULFILLED', 'FULFILLED')
                """, (rs, row) -> new Commitment(rs.getObject("id", UUID.class),
                rs.getBigDecimal("total_amount")), customerId);
    }
}
