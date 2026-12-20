package com.distribumind.modules.sales.infrastructure.persistence;

import static com.distribumind.modules.sales.presentation.dto.SalesOrderDtos.*;

import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SalesCommercialRepository {
    private static final String OPERATION = "SALES_CREDIT_EXCEPTION";
    private final JdbcTemplate jdbc;

    public SalesCommercialRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public CreditException propose(OrderSummary order, BigDecimal projected, BigDecimal excess, String reason) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO sales_credit_exception_requests
                  (id,sales_order_id,customer_id,order_version,commercial_amount,projected_exposure,approved_excess,reason)
                VALUES (?,?,?,?,?,?,?,?)
                """, id, order.id(), order.customerId(), order.version(), order.totalAmount(), projected, excess, reason);
        return currentRequest(order.id(), id);
    }

    public CreditException currentRequest(UUID order, UUID request) {
        return jdbc.query("""
                SELECT id,sales_order_id,customer_id,order_version,commercial_amount,projected_exposure,
                       approved_excess,reason,expires_at
                FROM sales_credit_exception_requests
                WHERE sales_order_id=? AND id=? AND expires_at > clock_timestamp()
                """, this::creditException,
                order, request).stream().findFirst().orElseThrow(() -> new ConflictException("Credit exception is missing or expired"));
    }

    public List<CreditExceptionView> activeRequests(OrderSummary order) {
        return jdbc.query("""
                SELECT request.*, review.approved_at IS NOT NULL AS approved
                FROM sales_credit_exception_requests request
                JOIN operation_reviews review ON review.operation=? AND review.record_id=request.id
                WHERE request.sales_order_id=? AND request.order_version=? AND expires_at > clock_timestamp()
                ORDER BY review.requested_at DESC, request.id
                """, (rs, row) -> new CreditExceptionView(creditException(rs, row), rs.getBoolean("approved")),
                OPERATION, order.id(), order.version());
    }

    private CreditException creditException(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new CreditException(rs.getObject("id", UUID.class), rs.getObject("sales_order_id", UUID.class),
                rs.getObject("customer_id", UUID.class), rs.getLong("order_version"), rs.getBigDecimal("commercial_amount"),
                rs.getBigDecimal("projected_exposure"), rs.getBigDecimal("approved_excess"), rs.getString("reason"),
                rs.getObject("expires_at", OffsetDateTime.class));
    }

    public void requireUnconsumedApproval(UUID request, UUID actor) {
        boolean approved = !jdbc.queryForList("""
                SELECT u.id FROM operation_reviews review JOIN users u ON u.id=review.approved_by
                JOIN sales_credit_exception_requests request ON request.id=review.record_id
                WHERE review.operation=? AND review.record_id=? AND review.requester=?
                  AND u.is_active AND request.expires_at > clock_timestamp()
                  AND EXISTS (SELECT 1 FROM user_roles grant_to_reviewer JOIN roles role ON role.id=grant_to_reviewer.role_id
                              WHERE grant_to_reviewer.user_id=u.id AND role.name IN ('FINANCE','SUPER_ADMIN'))
                  AND NOT EXISTS (SELECT 1 FROM sales_commercial_commitments used WHERE used.credit_exception_id=request.id)
                FOR SHARE OF u
                """, UUID.class, OPERATION, request, actor).isEmpty();
        if (!approved) throw new ConflictException("A current, unused independent Finance approval is required");
    }

    public Optional<Integer> terms(UUID order) {
        return jdbc.queryForList("SELECT terms_days FROM sales_commercial_commitments WHERE sales_order_id=?", Integer.class,
                order).stream().findFirst();
    }

    public Optional<ConfirmedCommand> command(UUID id) {
        return jdbc.query("""
                SELECT sales_order_id,payment_id,credit_exception_id,requested_version
                FROM sales_commercial_commitments WHERE command_id=?
                """, (rs, row) -> new ConfirmedCommand(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class),
                rs.getObject(3, UUID.class), rs.getObject(4, Long.class)), id).stream().findFirst();
    }

    public void recordCommitment(OrderSummary order, int terms, Confirmation request, BigDecimal prepaid) {
        try {
            jdbc.update("""
                    INSERT INTO sales_commercial_commitments
                        (sales_order_id,order_version,terms_days,payment_id,prepaid_amount,credit_exception_id,command_id,requested_version)
                    VALUES (?,?,?,?,?,?,?,?)
                    """, order.id(), order.version(), terms, request.paymentId(), prepaid, request.creditExceptionId(),
                    request.commandId(), request.expectedVersion());
        } catch (DuplicateKeyException duplicate) {
            throw new ConflictException("This order, approval or confirmation key has already been committed");
        }
    }

    public record ConfirmedCommand(UUID orderId, UUID paymentId, UUID creditExceptionId, Long expectedVersion) {}
}
