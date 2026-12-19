package com.distribumind.modules.finance;

import com.distribumind.modules.finance.presentation.dto.BillingDtos.Invoice;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class InvoiceEffectiveStatusTest {
    private Invoice invoice(String stored, String allocated, String credit, String outstanding, boolean overdue) {
        return new Invoice(null, "DM-INV-0013", null, null, LocalDate.of(2026, 12, 3),
                LocalDate.of(2027, 1, 2), new BigDecimal("642"), new BigDecimal(allocated),
                new BigDecimal(credit), new BigDecimal(outstanding), stored, overdue);
    }

    @Test void futureDueStoredOverdueUsesActualSettlement() {
        Invoice value = invoice("OVERDUE", "321", "43", "278", false);
        assertEquals("PARTIALLY_PAID", value.effectiveStatus());
        assertEquals("OVERDUE", value.status());
        assertEquals("UNPAID", invoice("OVERDUE", "0", "0", "642", false).effectiveStatus());
    }

    @Test void currentOverdueAndZeroBalancePreserveBusinessMeaning() {
        assertEquals("OVERDUE", invoice("UNPAID", "0", "0", "642", true).effectiveStatus());
        assertEquals("PAID", invoice("OVERDUE", "599", "43", "0", false).effectiveStatus());
        assertEquals("DRAFT", invoice("DRAFT", "0", "0", "0", false).effectiveStatus());
        assertEquals("VOID", invoice("VOID", "0", "0", "0", false).effectiveStatus());
    }
}
