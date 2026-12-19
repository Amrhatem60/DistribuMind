package com.distribumind.modules.auth.application.service;

import com.distribumind.modules.auth.domain.model.RefreshToken;
import com.distribumind.modules.auth.domain.model.User;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RefreshTokenRepository;
import com.distribumind.modules.auth.infrastructure.persistence.repository.UserRepository;
import com.distribumind.modules.auth.presentation.dto.AuthDtos.RefreshRequest;
import com.distribumind.shared.exception.ConflictException;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    @Mock
    private UserRepository users;
    @Mock
    private RefreshTokenRepository refreshTokens;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @InjectMocks
    private AuthService authService;

    @Test
    void inactiveUserCannotRefreshAnOtherwiseValidToken() {
        String rawToken = "refresh-token";
        RefreshToken storedToken = mock(RefreshToken.class);
        User inactiveUser = mock(User.class);
        Claims claims = mock(Claims.class);
        UUID userId = UUID.randomUUID();

        when(refreshTokens.findByTokenHash(anyString())).thenReturn(Optional.of(storedToken));
        when(storedToken.getRevokedAt()).thenReturn(null);
        when(storedToken.getExpiresAt()).thenReturn(Instant.now().plusSeconds(60));
        when(jwtService.parse(rawToken)).thenReturn(claims);
        when(claims.get("type", String.class)).thenReturn("refresh");
        when(claims.get("uid", String.class)).thenReturn(userId.toString());
        when(users.findByIdForUpdate(userId)).thenReturn(Optional.of(inactiveUser));
        when(inactiveUser.getId()).thenReturn(userId);
        when(storedToken.getUser()).thenReturn(inactiveUser);
        when(inactiveUser.isActive()).thenReturn(false);

        assertThrows(ConflictException.class,
                () -> authService.refresh(new RefreshRequest(rawToken)));

        verify(refreshTokens, never()).save(any(RefreshToken.class));
        verify(jwtService, never()).createAccessToken(eq(inactiveUser), anyString());
    }
}
