package com.distribumind.modules.auth.application.service;

import com.distribumind.modules.auth.infrastructure.persistence.repository.UserRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RefreshTokenRepository;
import java.time.Instant;
import java.util.UUID;

@Service
public class AppUserDetailsService implements UserDetailsService {
    private final UserRepository users;
    private final RefreshTokenRepository sessions;

    public AppUserDetailsService(UserRepository users, RefreshTokenRepository sessions) {
        this.users = users;
        this.sessions = sessions;
    }

    public UserDetails loadActiveSession(String email, UUID userId, String session) {
        var user = users.findById(userId)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        if (session == null || !user.getEmail().equals(email)
                || !sessions.existsByTokenHashAndUserIdAndRevokedAtIsNullAndExpiresAtAfter(session, userId, Instant.now())) {
            throw new UsernameNotFoundException("Session is unavailable");
        }
        return details(user);
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        com.distribumind.modules.auth.domain.model.User user = users.findByEmailIgnoreCase(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return details(user);
    }

    private UserDetails details(com.distribumind.modules.auth.domain.model.User user) {
        String[] roles = user.getRoles().stream()
                .map(role -> "ROLE_" + role.getName())
                .toArray(String[]::new);
        return User.withUsername(user.getEmail())
                .password(user.getPasswordHash())
                .authorities(roles)
                .accountExpired(false)
                .accountLocked(false)
                .credentialsExpired(false)
                .disabled(!user.isActive())
                .build();
    }
}
