package com.distribumind.modules.auth.application.service;

import com.distribumind.modules.auth.domain.model.User;
import com.distribumind.modules.audit.application.service.AuditService;
import com.distribumind.modules.auth.api.CurrentUserFacade;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RefreshTokenRepository;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RoleRepository;
import com.distribumind.modules.auth.infrastructure.persistence.repository.UserRepository;
import com.distribumind.modules.auth.presentation.dto.UserDtos.SetUserStatusRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserManagementServiceTest {
    @Mock
    private UserRepository users;
    @Mock
    private RoleRepository roles;
    @Mock
    private RefreshTokenRepository refreshTokens;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock private AccountAuthority authority;
    @Mock private AuditService audit;
    @Mock private CurrentUserFacade currentUser;
    @InjectMocks
    private UserManagementService service;

    @Test
    void deactivatingUserRevokesAllOutstandingRefreshTokens() {
        UUID userId = UUID.randomUUID();
        User user = mock(User.class);
        when(users.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
        when(user.getId()).thenReturn(userId);
        when(user.getFullName()).thenReturn("Inactive User");
        when(user.getEmail()).thenReturn("inactive@example.test");
        when(user.isActive()).thenReturn(false);
        when(user.getRoles()).thenReturn(Set.of());
        when(currentUser.currentUserId()).thenReturn(Optional.of(UUID.randomUUID()));

        service.setStatus(userId, new SetUserStatusRequest(false));

        verify(user).setActive(false);
        verify(refreshTokens).revokeAllActiveByUserId(eq(userId), any());
        verify(authority).lockChanges();
    }
}
