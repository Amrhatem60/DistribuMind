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
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.io.ByteArrayInputStream;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.util.Iterator;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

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
        if (!user.isActive()) throw new ConflictException("Invalid email or password");
        user = users.findByIdForUpdate(user.getId()).orElseThrow(() -> new ConflictException("Invalid email or password"));
        if (!user.isActive() || !user.getEmail().equalsIgnoreCase(request.email().trim())
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ConflictException("Invalid email or password");
        }
        return issue(user);
    }

    public TokenResponse loginWithVerifiedChallenge(UUID id, String identity) {
        User user = users.findByIdForUpdate(id).orElseThrow(PasswordlessAccounts::denied);
        if (!user.isActive() || user.isActivationPending() || user.getRoles().isEmpty()
                || !identity.startsWith("+") && !user.getEmail().equalsIgnoreCase(identity)) {
            throw PasswordlessAccounts.denied();
        }
        return issue(user);
    }

    public TokenResponse refresh(RefreshRequest request) {
        UUID userId;
        try {
            userId = refreshOwner(request.refreshToken());
        } catch (RuntimeException failure) {
            throw new ConflictException("Refresh token is invalid or expired");
        }
        User user = users.findByIdForUpdate(userId)
                .orElseThrow(() -> new ConflictException("Refresh token is invalid or expired"));
        String hash = hash(request.refreshToken());
        RefreshToken stored = refreshTokens.findByTokenHash(hash)
                .orElseThrow(() -> new ConflictException("Refresh token is invalid"));
        if (stored.getRevokedAt() != null || stored.getExpiresAt().isBefore(java.time.Instant.now())) {
            throw new ConflictException("Refresh token is invalid or expired");
        }
        if (!stored.getUser().getId().equals(userId) || !user.isActive()) {
            throw new ConflictException("Refresh token is invalid or expired");
        }
        Issued session = issueSession(user);
        stored.replaceWith(session.id());
        return session.response();
    }

    public void logout(LogoutRequest request) {
        UUID userId;
        try {
            userId = refreshOwner(request.refreshToken());
        } catch (RuntimeException invalid) {
            return;
        }
        if (users.findByIdForUpdate(userId).isPresent()) {
            refreshTokens.revokeSessionChain(hash(request.refreshToken()), userId, java.time.Instant.now());
        }
    }

    private UUID refreshOwner(String token) {
        var claims = jwtService.parse(token);
        if (!"refresh".equals(claims.get("type", String.class))) throw new IllegalArgumentException();
        return UUID.fromString(claims.get("uid", String.class));
    }

    public UserResponse uploadProfilePicture(String email, MultipartFile file) {
        User user = users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new NotFoundException("User not found"));
        user.setProfilePictureUrl(storeProfilePicture(user, file));
        users.save(user);
        return toResponse(user);
    }

    private String storeProfilePicture(User user, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Profile picture is required");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw new IllegalArgumentException("Profile picture must be 5 MB or smaller");
        }
        try {
            byte[] bytes = file.getBytes();
            String extension = validateImage(bytes);
            Path directory = Path.of("uploads", "profile-pictures").toAbsolutePath().normalize();
            Files.createDirectories(directory);
            String filename = UUID.randomUUID().toString() + extension;
            Path target = directory.resolve(filename);
            if (!target.getParent().equals(directory)) {
                throw new IllegalArgumentException("Invalid profile picture path");
            }
            Files.write(target, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            return "/uploads/profile-pictures/" + filename;
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Unable to store profile picture", e);
        }
    }

    private String validateImage(byte[] bytes) throws java.io.IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) throw new IllegalArgumentException("Profile picture is not a supported image");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException("Only valid JPG and PNG images are supported");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
                String extension = switch (format) {
                    case "jpeg", "jpg" -> ".jpg";
                    case "png" -> ".png";
                    default -> throw new IllegalArgumentException("Only valid JPG and PNG images are supported");
                };
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || (long) width * height > 20_000_000L) {
                    throw new IllegalArgumentException("Profile picture dimensions are invalid or too large");
                }
                BufferedImage decoded = reader.read(0);
                if (decoded == null) throw new IllegalArgumentException("Profile picture could not be decoded");
                decoded.flush();
                return extension;
            } finally {
                reader.dispose();
            }
        }
    }

    @Transactional(readOnly = true)
    public UserResponse me(String email) {
        User user = users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new NotFoundException("User not found"));
        return toResponse(user);
    }

    private TokenResponse issue(User user) {
        return issueSession(user).response();
    }

    private record Issued(UUID id, TokenResponse response) {}

    private Issued issueSession(User user) {
        String refreshToken = jwtService.createRefreshToken(user);
        String session = hash(refreshToken);
        String accessToken = jwtService.createAccessToken(user, session);
        RefreshToken stored = refreshTokens.save(new RefreshToken(user, session, jwtService.refreshExpiry()));
        return new Issued(stored.getId(),
                new TokenResponse(accessToken, refreshToken, jwtService.getAccessLifetimeSeconds(), toResponse(user)));
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.isActive(),
                user.getRoles().stream().map(role -> role.getName()).sorted().toList(),
                user.getPhone(),
                user.getProfilePictureUrl()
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
