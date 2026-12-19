package com.distribumind.modules.auth.presentation.controller;

import com.distribumind.modules.auth.application.service.UserManagementService;
import com.distribumind.modules.auth.presentation.dto.UserDtos.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
public class UserController {
    private final UserManagementService service;

    public UserController(UserManagementService service) {
        this.service = service;
    }

    @GetMapping
    public Page<UserAdminResponse> list(
            @PageableDefault(size = 20, sort = "email") Pageable pageable) {
        return service.list(pageable);
    }

    @GetMapping("/{id}")
    public UserAdminResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserAdminResponse create(@Valid @RequestBody CreateUserRequest request) {
        return service.create(request);
    }

    @PatchMapping("/{id}")
    public UserAdminResponse update(@PathVariable UUID id,
                                    @Valid @RequestBody UpdateUserRequest request) {
        return service.update(id, request);
    }

    @PatchMapping("/{id}/status")
    public UserAdminResponse status(@PathVariable UUID id,
                                    @Valid @RequestBody SetUserStatusRequest request) {
        return service.setStatus(id, request);
    }

    @PostMapping("/{id}/revoke-sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeSessions(@PathVariable UUID id) {
        service.revokeSessions(id);
    }
}
