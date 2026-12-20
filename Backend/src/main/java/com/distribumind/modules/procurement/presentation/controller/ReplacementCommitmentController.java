package com.distribumind.modules.procurement.presentation.controller;

import com.distribumind.modules.procurement.application.service.ReplacementCommitments;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReplacementCommitmentController {
    private final ReplacementCommitments service;

    public ReplacementCommitmentController(ReplacementCommitments service) { this.service=service; }

    @GetMapping("/purchase-orders/{order}/replacement-reviewers")
    @PreAuthorize("hasAnyRole('PURCHASING','SUPER_ADMIN')")
    public java.util.List<ReplacementCommitments.Reviewer> eligible(@PathVariable UUID order) {
        return service.eligibleReviewers(order);
    }

    @PostMapping("/purchase-orders/{order}/replacement-links")
    @PreAuthorize("hasAnyRole('PURCHASING','SUPER_ADMIN')")
    public ReplacementCommitments.Link link(@PathVariable UUID order,@Valid @RequestBody ReplacementCommitments.Request request) {
        return service.propose(order,request);
    }

    @GetMapping("/replacement-reviews")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public java.util.List<ReplacementCommitments.Link> queue() { return service.financeQueue(); }

    @PostMapping("/replacement-reviews/{line}")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public ReplacementCommitments.Link verify(@PathVariable UUID line,@Valid @RequestBody ReplacementCommitments.Evidence evidence) {
        return service.verify(line,evidence);
    }
}
