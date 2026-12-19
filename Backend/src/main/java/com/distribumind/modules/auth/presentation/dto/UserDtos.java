package com.distribumind.modules.auth.presentation.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public final class UserDtos {
    private UserDtos() {}

    public record CreateUserRequest(
            @NotBlank @Size(max=150) String fullName,
            @NotBlank @Email @Size(max=180) String email,
            @Size(min=8,max=64) String password,
            @NotEmpty List<@NotBlank String> roles
    ) {
        @Override public String toString() { return "CreateUserRequest[credentials redacted]"; }
    }

    public record UpdateUserRequest(
            @NotBlank @Size(max=150) String fullName,
            @NotBlank @Email @Size(max=180) String email,
            @NotEmpty List<@NotBlank String> roles
    ) {}

    public record SetUserStatusRequest(boolean active) {}

    public record UserAdminResponse(
            UUID id,
            String fullName,
            String email,
            boolean active,
            List<String> roles,
            boolean activationPending,
            String phone
    ) {}
}
