package com.distribumind.modules.auth.application.service;

import com.distribumind.modules.auth.domain.model.Role;
import com.distribumind.modules.auth.domain.model.User;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RefreshTokenRepository;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RoleRepository;
import com.distribumind.modules.auth.infrastructure.persistence.repository.UserRepository;
import com.distribumind.modules.auth.presentation.dto.UserDtos.*;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.audit.application.service.AuditService;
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
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class UserManagementService {
    private final UserRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final AccountAuthority authority;
    private final AuditService audit;
    private final CurrentUserFacade currentUser;

    public UserManagementService(UserRepository users,
                                 RoleRepository roles,
                                 RefreshTokenRepository refreshTokens,
                                 PasswordEncoder passwordEncoder, AccountAuthority authority,
                                 AuditService audit, CurrentUserFacade currentUser) {
        this.users = users;
        this.roles = roles;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.authority = authority;
        this.audit = audit;
        this.currentUser = currentUser;
    }

    public UserAdminResponse create(CreateUserRequest request) {
        authority.lockChanges();
        Set<Role> assigned = resolveRoles(request.roles());
        authority.check(null, assigned);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (email.endsWith(OtpIdentity.PHONE_DOMAIN)) throw new ConflictException("Reserved account identifier");
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email already exists");
        }
        User user = new User(
                request.fullName().trim(),
                email,
                passwordEncoder.encode(request.password() == null ? UUID.randomUUID().toString() : request.password())
        );
        user.setRoles(assigned);
        users.save(user);
        record(user, "USER_CREATED", "Administrator created an account and assigned roles");
        return response(user);
    }

    public UserAdminResponse update(UUID id, UpdateUserRequest request) {
        authority.lockChanges();
        User user = lock(id);
        Set<Role> updatedRoles = resolveRoles(request.roles());
        authority.check(user, updatedRoles);
        if (user.isActive() && AccountAuthority.has(user.getRoles(), "SUPER_ADMIN")
                && !AccountAuthority.has(updatedRoles, "SUPER_ADMIN") && !authority.hasOtherActiveSuperAdmin(user)) {
            throw new ConflictException("At least one active Super Admin is required");
        }
        if (updatedRoles.stream().noneMatch(role -> role.getName().equals("WAREHOUSE"))) {
            requireNoCurrentPrimary(id);
        }
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if ((email.endsWith(OtpIdentity.PHONE_DOMAIN) || user.getEmail().endsWith(OtpIdentity.PHONE_DOMAIN))
                && !email.equals(user.getEmail())) throw new ConflictException("The sign-in identifier is reserved");
        if (users.existsByEmailIgnoreCaseAndIdNot(email, id)) throw new ConflictException("Email already exists");
        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        user.setRoles(updatedRoles);
        refreshTokens.revokeAllActiveByUserId(id, Instant.now());
        record(user, "USER_UPDATED", "Administrator updated the profile or roles and revoked sessions");
        return response(user);
    }

    public UserAdminResponse setStatus(UUID id, SetUserStatusRequest request) {
        authority.lockChanges();
        User user = lock(id);
        authority.check(user, user.getRoles());
        if (!request.active()) {
            if (user.isActive() && AccountAuthority.has(user.getRoles(), "SUPER_ADMIN")
                    && !authority.hasOtherActiveSuperAdmin(user)) {
                throw new ConflictException("At least one active Super Admin is required");
            }
            requireNoCurrentPrimary(id);
        } else if (user.getRoles().isEmpty()) {
            throw new ConflictException("Assign an approved role before activating this account");
        }
        user.setActive(request.active());
        if (request.active()) user.setActivationPending(false);
        if (!request.active()) {
            refreshTokens.revokeAllActiveByUserId(id, Instant.now());
        }
        record(user, "USER_STATUS_CHANGED", request.active() ? "Account activated" : "Account deactivated and sessions revoked");
        return response(user);
    }

    public void revokeSessions(UUID id) {
        authority.lockChanges();
        User user = lock(id);
        authority.check(user, user.getRoles());
        refreshTokens.revokeAllActiveByUserId(id, Instant.now());
        record(user, "USER_SESSIONS_REVOKED", "Administrator revoked account sessions");
    }

    private void record(User user, String action, String summary) {
        audit.record(currentUser.currentUserId().orElseThrow(), action, "USER", user.getId().toString(), summary);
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
            String normalized = name.trim().toUpperCase(Locale.ROOT);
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
                user.getRoles().stream().map(Role::getName).sorted().toList(),
                user.isActivationPending(), user.getPhone()
        );
    }
}
