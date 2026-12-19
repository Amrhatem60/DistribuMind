package com.distribumind.modules.auth.presentation.controller;

import com.distribumind.modules.auth.application.service.MockOtpChallenges;
import com.distribumind.modules.auth.application.service.MockOtpChallenges.Purpose;
import com.distribumind.modules.auth.application.service.MockOtpMode;
import com.distribumind.modules.auth.application.service.PasswordlessAccounts;
import com.distribumind.modules.auth.application.service.RegistrationThrottle;
import com.distribumind.modules.auth.presentation.dto.AuthDtos.TokenResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/auth/otp")
public class PasswordlessController {
    private final MockOtpMode mode;
    private final MockOtpChallenges challenges;
    private final PasswordlessAccounts accounts;
    private final RegistrationThrottle throttle;

    public PasswordlessController(MockOtpMode mode, MockOtpChallenges challenges,
                                  PasswordlessAccounts accounts, RegistrationThrottle throttle) {
        this.mode = mode;
        this.challenges = challenges;
        this.accounts = accounts;
        this.throttle = throttle;
    }

    public record Issue(@NotBlank @Size(max = 180) String identifier, @NotNull Purpose purpose) {
        @Override public String toString() { return "Issue[identifier redacted]"; }
    }
    public record Verify(@NotNull UUID challengeId, @NotBlank @Pattern(regexp = "[0-9]{4}") String code) {
        @Override public String toString() { return "Verify[challenge redacted]"; }
    }
    public record Registration(@NotNull UUID ticket, @NotBlank @Size(max = 150) String fullName) {
        @Override public String toString() { return "Registration[profile redacted]"; }
    }
    public record RegistrationTicket(UUID ticket) {
        @Override public String toString() { return "RegistrationTicket[ticket redacted]"; }
    }

    @GetMapping("/mode")
    public ResponseEntity<Boolean> mode(HttpServletRequest request) {
        if (mode.enabled()) mode.requireLoopback(request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(mode.enabled());
    }

    @PostMapping("/request")
    public ResponseEntity<MockOtpChallenges.Delivery> request(@Valid @RequestBody Issue body, HttpServletRequest request) {
        mode.requireLoopback(request);
        throttle.check(request.getRemoteAddr());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(challenges.issue(body.identifier(), body.purpose()));
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody Verify body, HttpServletRequest request) {
        mode.requireLoopback(request);
        String identity = challenges.verify(body.challengeId(), Purpose.LOGIN, body.code());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(accounts.login(identity));
    }

    @PostMapping("/verify-registration")
    public ResponseEntity<RegistrationTicket> verify(@Valid @RequestBody Verify body, HttpServletRequest request) {
        mode.requireLoopback(request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new RegistrationTicket(challenges.verifyRegistration(body.challengeId(), body.code())));
    }

    @PostMapping("/register")
    public ResponseEntity<Void> register(@Valid @RequestBody Registration body, HttpServletRequest request) {
        mode.requireLoopback(request);
        accounts.register(challenges.redeem(body.ticket()), body.fullName());
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).build();
    }
}
