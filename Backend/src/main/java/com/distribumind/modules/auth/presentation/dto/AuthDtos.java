package com.distribumind.modules.auth.presentation.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record RegisterRequest(
            @NotBlank @Size(max=150) String fullName,
            @NotBlank @Email @Size(max=180) String email,
            @NotBlank @Size(min=8,max=100) String password,
            @NotBlank @Size(min=8,max=100) String confirmPassword,
            @Size(max=40) String phone
    ) {}

    public record LogoutRequest(@NotBlank String refreshToken) {}

    public record TokenResponse(
            String accessToken,
            String refreshToken,
            long expiresInSeconds,
            UserResponse user
    ) {}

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
