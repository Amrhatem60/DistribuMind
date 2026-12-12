package com.distribumind.modules.sales.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface SalesCommitmentReader {
    List<Commitment> confirmedForCustomer(UUID customerId);

    record Commitment(UUID orderId, BigDecimal total, BigDecimal prepaid) {}
}
