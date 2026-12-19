package com.distribumind.modules.auth.presentation.controller;

import com.distribumind.modules.auth.application.service.AuthService;
import com.distribumind.modules.auth.application.service.MockOtpMode;
import com.distribumind.modules.auth.presentation.dto.AuthDtos.*;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/auth")
public class AuthController {
    private final AuthService authService;
    private final MockOtpMode mockOtp;

    public AuthController(AuthService authService, MockOtpMode mockOtp) {
        this.authService = authService;
        this.mockOtp = mockOtp;
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        if (mockOtp.enabled()) throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND);
        return authService.login(request);
    }

    @PostMapping(value="/profile-picture", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public UserResponse profilePicture(
            Authentication authentication,
            @RequestParam("file") MultipartFile file
    ) {
        return authService.uploadProfilePicture(authentication.getName(), file);
    }

    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody LogoutRequest request) {
        authService.logout(request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public UserResponse me(Authentication authentication) {
        return authService.me(authentication.getName());
    }
}
