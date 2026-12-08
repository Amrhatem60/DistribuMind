package com.distribumind.modules.auth.presentation.controller;

import com.distribumind.modules.auth.application.service.AuthService;
import com.distribumind.modules.auth.application.service.RegistrationThrottle;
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
    private final RegistrationThrottle registrationThrottle;

    public AuthController(AuthService authService, RegistrationThrottle registrationThrottle) {
        this.authService = authService;
        this.registrationThrottle = registrationThrottle;
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/register")
    public TokenResponse register(@Valid @RequestBody RegisterRequest registration, HttpServletRequest request) {
        registrationThrottle.check(request.getRemoteAddr());
        return authService.register(registration);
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
