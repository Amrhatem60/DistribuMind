package com.distribumind.modules.sales.presentation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class SalesOrderDtos {
    private SalesOrderDtos() {}

    public enum PaymentType { CASH, CREDIT }

    public record DraftRequest(@NotNull UUID customerId, @NotNull UUID warehouseId,
                               @NotNull LocalDate orderDate, LocalDate requiredDate,
                               @NotNull PaymentType paymentType,
                               @NotEmpty List<@NotNull @Valid LineRequest> items) {}

    public record LineRequest(@NotNull UUID productId,
                              @NotNull @DecimalMin("0.001") @Digits(integer = 11, fraction = 3) BigDecimal quantity,
                              @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal discount) {}

    public record Confirmation(@Size(max = 1000) String discountReason, @Size(max = 1000) String creditReason) {}

    public record Cancellation(@jakarta.validation.constraints.NotBlank @Size(max = 1000) String reason) {}

    public record OrderSummary(UUID id, String orderNumber, UUID customerId, UUID warehouseId,
                               LocalDate orderDate, LocalDate requiredDate, PaymentType paymentType,
                               String status, BigDecimal subtotal, BigDecimal discountTotal,
                               BigDecimal totalAmount, long version) {}

    public record OrderLine(UUID id, UUID productId, UUID priceListId, BigDecimal quantity,
                            BigDecimal unitPrice, BigDecimal discount, BigDecimal lineTotal,
                            BigDecimal reservedQty, BigDecimal fulfilledQty) {}

    public record OrderDetail(OrderSummary order, List<OrderLine> items, boolean belowCostWarning) {}
}
