package com.distribumind.modules.auth.presentation.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.distribumind.modules.auth.domain.model.Role;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RoleRepository;

@RestController
@RequestMapping("/api/v1/roles")
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
public class RoleController {
    private final RoleRepository roles;

    public RoleController(RoleRepository roles) {
        this.roles = roles;
    }

    @GetMapping
    public List<RoleResponse> list() {
        return roles.findAll().stream()
                .sorted(java.util.Comparator.comparing(Role::getName))
                .map(role -> new RoleResponse(role.getId(), role.getName()))
                .toList();
    }

    public record RoleResponse(UUID id, String name) {}
}
