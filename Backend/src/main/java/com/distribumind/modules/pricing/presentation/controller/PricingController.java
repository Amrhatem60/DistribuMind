package com.distribumind.modules.pricing.presentation.controller;

import static com.distribumind.modules.pricing.presentation.dto.PriceListDtos.*;

import com.distribumind.modules.pricing.application.service.PricingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('MANAGER','PURCHASING','SALES_REP','FINANCE','SUPER_ADMIN')")
public class PricingController {
    private final PricingService pricing;

    public PricingController(PricingService pricing) {
        this.pricing = pricing;
    }

    @GetMapping("/price-lists")
    public List<PriceList> list(@RequestParam(required = false) UUID customerId, Authentication auth) {
        return pricing.list(scoped(auth), customerId);
    }

    @GetMapping("/price-lists/{id}")
    public PriceListDetail get(@PathVariable UUID id, Authentication auth) {
        return pricing.detail(id, scoped(auth));
    }

    @PostMapping("/price-lists")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public PriceListDetail create(@Valid @RequestBody ListRequest request) {
        return pricing.save(null, request);
    }

    @PatchMapping("/price-lists/{id}")
    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public PriceListDetail update(@PathVariable UUID id, @Valid @RequestBody ListRequest request) {
        return pricing.save(id, request);
    }

    @PostMapping("/price-lists/{id}/items")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('MANAGER','SUPER_ADMIN')")
    public PriceListDetail addTier(@PathVariable UUID id, @Valid @RequestBody TierRequest request) {
        return pricing.addTier(id, request);
    }

    @GetMapping("/pricing/quote")
    public Quote quote(@RequestParam(required = false) UUID customerId, @RequestParam UUID productId,
                       @RequestParam @DecimalMin("0.001") @Digits(integer = 11, fraction = 3) BigDecimal quantity,
                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                       Authentication auth) {
        return pricing.quote(customerId, productId, quantity, date, scoped(auth));
    }

    private boolean scoped(Authentication auth) {
        return auth.getAuthorities().stream().noneMatch(authority ->
                List.of("ROLE_MANAGER", "ROLE_FINANCE", "ROLE_PURCHASING", "ROLE_SUPER_ADMIN").contains(authority.getAuthority()));
    }
}
