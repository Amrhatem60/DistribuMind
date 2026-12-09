package com.distribumind.modules.finance.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface ReturnBilling {
    InvoicedSale lockIssuedSale(UUID invoiceId);
    InvoicedSale issuedSale(UUID invoiceId);
    List<InvoiceReference> issuedSales(UUID actor,int page, int size);

    void creditReturn(UUID invoiceId, UUID returnId, BigDecimal amount);

    record InvoicedSale(UUID customerId, UUID orderId, List<InvoicedLine> lines) {}
    record InvoicedLine(UUID fulfilmentItemId, BigDecimal quantity, BigDecimal net) {}
    record InvoiceReference(UUID id, String number) {}
}
