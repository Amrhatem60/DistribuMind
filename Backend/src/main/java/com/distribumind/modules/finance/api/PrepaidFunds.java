package com.distribumind.modules.finance.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface PrepaidFunds {
    void requireAvailable(UUID payment, UUID customer, BigDecimal amount);

    List<AvailablePayment> availableFor(UUID customer);

    record AvailablePayment(UUID id, String number, BigDecimal available) {}
}
