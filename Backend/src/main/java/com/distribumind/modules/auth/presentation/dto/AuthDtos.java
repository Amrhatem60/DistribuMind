package com.distribumind.modules.auth.presentation.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {
        @Override public String toString() { return "LoginRequest[credentials redacted]"; }
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
        @Override public String toString() { return "RefreshRequest[token redacted]"; }
    }

    public record LogoutRequest(@NotBlank String refreshToken) {
        @Override public String toString() { return "LogoutRequest[token redacted]"; }
    }

    public record TokenResponse(
            String accessToken,
            String refreshToken,
            long expiresInSeconds,
            UserResponse user
    ) {
        @Override public String toString() { return "TokenResponse[tokens redacted]"; }
    }

    public record UserResponse(
            UUID id,
            String fullName,
            String email,
            boolean active,
            List<String> roles,
            String phone,
            String profilePictureUrl
    ) {}
}
