package com.distribumind.modules.finance.presentation.controller;

import static com.distribumind.modules.finance.presentation.dto.BillingDtos.*;

import com.distribumind.modules.finance.application.service.BillingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class BillingController {
    private final BillingService billing;

    public BillingController(BillingService billing) {
        this.billing = billing;
    }

    @GetMapping("/invoices")
    @PreAuthorize("hasAnyRole('MANAGER','FINANCE','SALES_REP','SUPER_ADMIN')")
    public List<Invoice> invoices(Authentication auth, @RequestParam(defaultValue = "0") @Min(0) int page,
                                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return billing.invoices(scoped(auth), page, size);
    }

    @GetMapping("/invoices/{id}")
    @PreAuthorize("hasAnyRole('MANAGER','FINANCE','SALES_REP','SUPER_ADMIN')")
    public InvoiceDetail invoice(@PathVariable UUID id, Authentication auth) {
        return billing.invoice(id, scoped(auth));
    }

    @GetMapping("/invoices/{id}/document")
    @PreAuthorize("hasAnyRole('MANAGER','FINANCE','SALES_REP','SUPER_ADMIN')")
    public ResponseEntity<InvoiceDocument> invoiceDocument(@PathVariable UUID id, Authentication auth) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(billing.invoiceDocument(id, scoped(auth)));
    }

    @GetMapping("/customers/{id}/open-invoices")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public List<Invoice> open(@PathVariable UUID id) {
        return billing.openInvoices(id);
    }

    @PostMapping("/invoices")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public InvoiceDetail draft(@Valid @RequestBody InvoiceRequest request) {
        return billing.createInvoice(request);
    }

    @PostMapping("/invoices/{id}/issue")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public InvoiceDetail issue(@PathVariable UUID id) {
        return billing.issue(id);
    }

    @PostMapping("/invoices/{id}/void")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public InvoiceDetail voidInvoice(@PathVariable UUID id, @Valid @RequestBody VoidRequest request) {
        return billing.voidInvoice(id, request.reason());
    }

    @GetMapping("/payments")
    @PreAuthorize("hasAnyRole('MANAGER','FINANCE','SUPER_ADMIN')")
    public List<Payment> payments(@RequestParam(defaultValue = "0") @Min(0) int page,
                                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return billing.payments(page, size);
    }

    @GetMapping("/payments/{id}")
    @PreAuthorize("hasAnyRole('MANAGER','FINANCE','SUPER_ADMIN')")
    public Payment payment(@PathVariable UUID id) {
        return billing.payment(id);
    }

    @PostMapping("/payments")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public Payment payment(@RequestHeader("Idempotency-Key") UUID key, @Valid @RequestBody PaymentRequest request) {
        return billing.recordPayment(key, request);
    }

    @PostMapping("/payments/{id}/allocations")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public Settlement allocatePayment(@PathVariable UUID id, @RequestHeader("Idempotency-Key") UUID key,
                                      @Valid @RequestBody Allocation request) {
        return billing.applyPayment(key, id, request);
    }

    @GetMapping("/customers/{id}/credits")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public List<CustomerCredit> credits(@PathVariable UUID id) {
        return billing.customerCredits(id);
    }

    @PostMapping("/customer-credits/{id}/allocations")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public Settlement allocateCredit(@PathVariable UUID id, @RequestHeader("Idempotency-Key") UUID key,
                                     @Valid @RequestBody Allocation request) {
        return billing.applyCredit(key, id, request);
    }

    @GetMapping("/invoices/{id}/corrections")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public List<Correction> corrections(@PathVariable UUID id) {
        return billing.corrections(id);
    }

    @PostMapping("/invoices/{id}/corrections")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public Correction requestCorrection(@PathVariable UUID id, @RequestHeader("Idempotency-Key") UUID key,
                                        @Valid @RequestBody CorrectionRequest request) {
        return billing.requestCorrection(key, id, request);
    }

    @PostMapping("/invoices/{id}/corrections/{correctionId}/approve")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public Correction approveCorrection(@PathVariable UUID id, @PathVariable UUID correctionId) {
        return billing.approveCorrection(id, correctionId);
    }

    private boolean scoped(Authentication auth) {
        return auth.getAuthorities().stream().noneMatch(authority ->
                java.util.Set.of("ROLE_MANAGER", "ROLE_FINANCE", "ROLE_SUPER_ADMIN").contains(authority.getAuthority()));
    }
}
