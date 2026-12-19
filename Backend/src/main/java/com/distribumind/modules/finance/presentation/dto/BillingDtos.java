package com.distribumind.modules.finance.presentation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class BillingDtos {
    private BillingDtos() {}

    public record InvoiceRequest(@NotNull UUID salesOrderId, @NotEmpty List<@NotNull UUID> fulfilmentIds) {}
    public record VoidRequest(@NotBlank @Size(max = 1000) String reason) {}

    public record Invoice(UUID id, String number, UUID customerId, UUID salesOrderId, LocalDate issueDate,
                          LocalDate dueDate, BigDecimal total, BigDecimal allocated, BigDecimal approvedCredits,
                          BigDecimal outstanding, String status, boolean overdue) {
        /** Current collection classification. Stored workflow status remains available for transaction guards. */
        @com.fasterxml.jackson.annotation.JsonProperty("effectiveStatus")
        public String effectiveStatus() {
            if ("DRAFT".equals(status) || "VOID".equals(status)) return status;
            if (outstanding.signum() == 0) return "PAID";
            if (overdue) return "OVERDUE";
            return allocated.add(approvedCredits).signum() > 0 ? "PARTIALLY_PAID" : "UNPAID";
        }
    }

    public record InvoiceLine(UUID fulfilmentItemId, UUID productId, BigDecimal quantity, BigDecimal unitPrice,
                              BigDecimal discount, BigDecimal total) {}

    public record InvoiceDetail(Invoice invoice, List<InvoiceLine> items, List<PaymentHistoryEntry> paymentHistory) {}
    public record InvoiceDocument(com.fasterxml.jackson.databind.JsonNode snapshot, String status,
                                  InvoiceSettlementSummary settlement) {}
    public record InvoiceSettlementSummary(BigDecimal allocated, BigDecimal approvedCredits,
                                           BigDecimal outstanding, LocalDate asOf) {}

    public record PaymentHistoryEntry(UUID id, String number, LocalDate date, BigDecimal allocatedAmount) {}

    public enum PaymentMethod { CASH, TRANSFER, CHEQUE }

    public record PaymentRequest(@NotNull UUID customerId, @NotNull LocalDate paymentDate,
                                 @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
                                 @NotNull PaymentMethod method, @Size(max = 100) String reference,
                                 List<@NotNull @Valid Allocation> allocations) {
        public PaymentRequest {
            allocations = allocations == null ? List.of() : List.copyOf(allocations);
        }
    }

    public record Allocation(@NotNull UUID invoiceId,
                             @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount) {}

    public record Payment(UUID id, String number, UUID customerId, LocalDate paymentDate, BigDecimal amount,
                          String method, String reference, String status, List<Allocation> allocations,
                          BigDecimal unallocated, BigDecimal available, List<Settlement> entries) {}

    public record Settlement(UUID id, UUID invoiceId, UUID paymentId, UUID creditNoteId, BigDecimal amount,
                             UUID prepaidOrderId) {}

    public record CustomerCredit(UUID id, String number, UUID customerId, BigDecimal originalAmount,
                                 BigDecimal remaining) {}

    public record CorrectionRequest(UUID paymentAllocationId, @NotBlank @Size(max = 1000) String reason) {}

    public record Correction(UUID id, UUID customerId, UUID invoiceId, UUID paymentAllocationId, long observedVersion,
                             String reason, boolean applied) {}
}
