package com.distribumind.modules.auth.application.service;

import com.distribumind.modules.auth.domain.model.RefreshToken;
import com.distribumind.modules.auth.domain.model.User;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RefreshTokenRepository;
import com.distribumind.modules.auth.infrastructure.persistence.repository.UserRepository;
import com.distribumind.modules.auth.presentation.dto.AuthDtos.*;
import com.distribumind.shared.exception.ConflictException;
import com.distribumind.shared.exception.NotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

@Service
@Transactional
public class AuthService {
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository users,
                       RefreshTokenRepository refreshTokens,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public TokenResponse login(LoginRequest request) {
        User user = users.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new ConflictException("Invalid email or password"));
        if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ConflictException("Invalid email or password");
        }
        return issue(user);
    }

    public TokenResponse refresh(RefreshRequest request) {
        String hash = hash(request.refreshToken());
        RefreshToken stored = refreshTokens.findByTokenHash(hash)
                .orElseThrow(() -> new ConflictException("Refresh token is invalid"));
        if (stored.getRevokedAt() != null || stored.getExpiresAt().isBefore(java.time.Instant.now())) {
            throw new ConflictException("Refresh token is invalid or expired");
        }
        jwtService.parse(request.refreshToken());
        if (!"refresh".equals(jwtService.parse(request.refreshToken()).get("type", String.class))) {
            throw new ConflictException("Refresh token is invalid");
        }
        stored.revoke();
        return issue(stored.getUser());
    }

    public void logout(LogoutRequest request) {
        refreshTokens.findByTokenHash(hash(request.refreshToken()))
                .ifPresent(RefreshToken::revoke);
    }

    @Transactional(readOnly = true)
    public UserResponse me(String email) {
        User user = users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new NotFoundException("User not found"));
        return toResponse(user);
    }

    private TokenResponse issue(User user) {
        String accessToken = jwtService.createAccessToken(user);
        String refreshToken = jwtService.createRefreshToken(user);
        refreshTokens.save(new RefreshToken(user, hash(refreshToken), jwtService.refreshExpiry()));
        return new TokenResponse(accessToken, refreshToken, jwtService.getAccessLifetimeSeconds(), toResponse(user));
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.isActive(),
                user.getRoles().stream().map(role -> role.getName()).sorted().toList()
        );
    }

    private String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Unable to hash refresh token", e);
        }
    }
}
