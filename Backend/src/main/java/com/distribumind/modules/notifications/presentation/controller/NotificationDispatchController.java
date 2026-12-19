package com.distribumind.modules.notifications.presentation.controller;

import com.distribumind.modules.notifications.application.service.NotificationDispatchService;
import com.distribumind.modules.notifications.application.service.NotificationDispatchService.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notification-management")
public class NotificationDispatchController {
    private final NotificationDispatchService service;

    public NotificationDispatchController(NotificationDispatchService service) {
        this.service = service;
    }

    @PostMapping("/preview")
    public Preview preview(@Valid @RequestBody Draft draft) {
        return service.preview(draft);
    }

    @PostMapping("/send")
    public int send(@Valid @RequestBody Confirmation confirmation) {
        return service.send(confirmation);
    }

    @GetMapping
    public List<Dispatch> history() {
        return service.history();
    }

    @GetMapping("/{id}/recipients")
    public List<Recipient> recipients(@PathVariable UUID id) {
        return service.deliveries(id);
    }
}
