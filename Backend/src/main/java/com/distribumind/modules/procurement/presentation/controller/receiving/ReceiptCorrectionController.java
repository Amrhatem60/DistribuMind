package com.distribumind.modules.procurement.presentation.controller.receiving;

import com.distribumind.modules.procurement.application.service.receiving.ReceiptCorrectionService;
import com.distribumind.modules.procurement.application.service.receiving.ReceiptCorrectionService.Command;
import com.distribumind.modules.procurement.application.service.receiving.ReceiptCorrectionService.Request;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReceiptCorrectionController {
    private final ReceiptCorrectionService service;

    public ReceiptCorrectionController(ReceiptCorrectionService service) { this.service = service; }

    @PostMapping("/goods-receipts/{receipt}/corrections")
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public ReceiptCorrectionService.View submit(@PathVariable UUID receipt, @Valid @RequestBody Request request) {
        return service.submit(receipt,request);
    }

    @GetMapping("/goods-receipts/{receipt}/corrections")
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public java.util.List<ReceiptCorrectionService.View> list(@PathVariable UUID receipt) {
        return service.list(receipt);
    }

    @GetMapping("/goods-receipts/{receipt}/correction-reviewers")
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public java.util.List<ReceiptCorrectionService.FinanceReviewer> reviewers(@PathVariable UUID receipt) {
        return service.financeReviewers(receipt);
    }

    @GetMapping("/goods-receipts/{receipt}/rejected-custody")
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public java.util.List<ReceiptCorrectionService.Custody> custody(@PathVariable UUID receipt) {
        return service.custody(receipt);
    }

    @PostMapping("/goods-receipts/{receipt}/rejected-custody/{item}/handover")
    @PreAuthorize("hasAnyRole('WAREHOUSE','SUPER_ADMIN')")
    public ReceiptCorrectionService.Custody handover(@PathVariable UUID receipt,@PathVariable UUID item,
            @Valid @RequestBody ReceiptCorrectionService.Disposition request) {
        return service.confirmRejectedHandover(receipt,item,request);
    }

    @GetMapping("/receipt-correction-reviews")
    @PreAuthorize("hasAnyRole('FINANCE','SUPER_ADMIN')")
    public java.util.List<ReceiptCorrectionService.View> financeQueue() {
        return service.financeQueue();
    }

    @PostMapping("/goods-receipts/{receipt}/corrections/{id}/commands")
    @PreAuthorize("hasAnyRole('WAREHOUSE','FINANCE','SUPER_ADMIN')")
    public ReceiptCorrectionService.View command(@PathVariable UUID receipt, @PathVariable UUID id,
                                                @Valid @RequestBody Command command) {
        return service.command(receipt,id,command);
    }
}
