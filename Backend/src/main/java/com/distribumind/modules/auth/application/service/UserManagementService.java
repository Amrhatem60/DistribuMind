package com.distribumind.modules.auth.application.service;

import com.distribumind.modules.auth.domain.model.Role;
import com.distribumind.modules.auth.domain.model.User;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RefreshTokenRepository;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RoleRepository;
import com.distribumind.modules.auth.infrastructure.persistence.repository.UserRepository;
import com.distribumind.modules.auth.presentation.dto.UserDtos.*;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class UserManagementService {
    private final UserRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;

    public UserManagementService(UserRepository users,
                                 RoleRepository roles,
                                 RefreshTokenRepository refreshTokens,
                                 PasswordEncoder passwordEncoder) {
        this.users = users;
        this.roles = roles;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
    }

    public UserAdminResponse create(CreateUserRequest request) {
        String email = request.email().trim().toLowerCase();
        if (users.findByEmailIgnoreCase(email).isPresent()) {
            throw new ConflictException("Email already exists");
        }
        User user = new User(
                request.fullName().trim(),
                email,
                passwordEncoder.encode(request.password())
        );
        user.setRoles(resolveRoles(request.roles()));
        return response(users.save(user));
    }

    public UserAdminResponse update(UUID id, UpdateUserRequest request) {
        User user = lock(id);
        Set<Role> updatedRoles = resolveRoles(request.roles());
        if (updatedRoles.stream().noneMatch(role -> role.getName().equals("WAREHOUSE"))) {
            requireNoCurrentPrimary(id);
        }
        String email = request.email().trim().toLowerCase();
        users.findByEmailIgnoreCase(email).ifPresent(existing -> {
            if (!existing.getId().equals(id)) {
                throw new ConflictException("Email already exists");
            }
        });
        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        user.setRoles(updatedRoles);
        return response(user);
    }

    public UserAdminResponse setStatus(UUID id, SetUserStatusRequest request) {
        User user = lock(id);
        if (!request.active()) {
            requireNoCurrentPrimary(id);
        }
        user.setActive(request.active());
        if (!request.active()) {
            refreshTokens.revokeAllActiveByUserId(id, Instant.now());
        }
        return response(user);
    }

    @Transactional(readOnly = true)
    public UserAdminResponse get(UUID id) {
        return response(find(id));
    }

    @Transactional(readOnly = true)
    public Page<UserAdminResponse> list(Pageable pageable) {
        return users.findAll(pageable).map(this::response);
    }

    private Set<Role> resolveRoles(List<String> names) {
        Set<Role> resolved = new HashSet<>();
        for (String name : names) {
            String normalized = name.trim().toUpperCase();
            resolved.add(roles.findByName(normalized)
                    .orElseThrow(() -> new NotFoundException("Role not found: " + normalized)));
        }
        return resolved;
    }

    private User lock(UUID id) {
        return users.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("User not found"));
    }

    private void requireNoCurrentPrimary(UUID id) {
        if (users.hasCurrentPrimaryWarehouse(id)) {
            throw new ConflictException("Reassign or revoke primary warehouse management before removing eligibility");
        }
    }

    private User find(UUID id) {
        return users.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private UserAdminResponse response(User user) {
        return new UserAdminResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.isActive(),
                user.getRoles().stream().map(Role::getName).sorted().toList()
        );
    }
}
