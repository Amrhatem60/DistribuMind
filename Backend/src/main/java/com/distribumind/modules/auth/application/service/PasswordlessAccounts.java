package com.distribumind.modules.auth.application.service;

import com.distribumind.modules.auth.domain.model.User;
import com.distribumind.modules.auth.infrastructure.persistence.repository.UserRepository;
import com.distribumind.modules.auth.presentation.dto.AuthDtos.TokenResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class PasswordlessAccounts {
    private final UserRepository users;
    private final AccountAuthority authority;
    private final PasswordEncoder passwords;
    private final AuthService auth;

    public PasswordlessAccounts(UserRepository users, AccountAuthority authority,
                                PasswordEncoder passwords, AuthService auth) {
        this.users = users;
        this.authority = authority;
        this.passwords = passwords;
        this.auth = auth;
    }

    @Transactional
    public TokenResponse login(String identity) {
        authority.lockChanges();
        List<User> matches = matches(identity);
        if (matches.size() != 1) throw denied();
        return auth.loginWithVerifiedChallenge(matches.get(0).getId(), identity);
    }

    @Transactional
    public void register(String identity, String fullName) {
        authority.lockChanges();
        if (!matches(identity).isEmpty()) return;
        boolean phone = identity.startsWith("+");
        String email = phone ? UUID.randomUUID() + OtpIdentity.PHONE_DOMAIN : identity;
        User user = new User(fullName.strip(), email, passwords.encode(UUID.randomUUID().toString()));
        if (phone) user.setPhone(identity);
        user.setActive(false);
        user.setActivationPending(true);
        users.save(user);
    }

    private List<User> matches(String identity) {
        return identity.startsWith("+") ? users.findByInternationalPhone(identity)
                : users.findAllByEmailIgnoreCase(identity);
    }

    static ResponseStatusException denied() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign-in could not be completed. Contact your administrator if needed.");
    }
}
