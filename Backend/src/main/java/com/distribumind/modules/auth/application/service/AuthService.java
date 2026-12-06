package com.distribumind.modules.auth.application.service;

import com.distribumind.modules.auth.domain.model.RefreshToken;
import com.distribumind.modules.auth.domain.model.User;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RefreshTokenRepository;
import com.distribumind.modules.auth.infrastructure.persistence.repository.RoleRepository;
import com.distribumind.modules.auth.infrastructure.persistence.repository.UserRepository;
import com.distribumind.modules.auth.domain.model.Role;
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
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class AuthService {
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RoleRepository roles;

    public AuthService(UserRepository users,
                       RefreshTokenRepository refreshTokens,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       RoleRepository roles) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.roles = roles;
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
        if (!"refresh".equals(jwtService.parse(request.refreshToken()).get("type", String.class))) {
            throw new ConflictException("Refresh token is invalid");
        }
        User user = stored.getUser();
        if (!user.isActive()) {
            throw new ConflictException("Refresh token is invalid or expired");
        }
        stored.revoke();
        return issue(user);
    }

    public void logout(LogoutRequest request) {
        refreshTokens.findByTokenHash(hash(request.refreshToken()))
                .ifPresent(RefreshToken::revoke);
    }

    public TokenResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (!request.password().equals(request.confirmPassword())) {
            throw new ConflictException("Password confirmation does not match");
        }
        if (users.findByEmailIgnoreCase(email).isPresent()) {
            throw new ConflictException("Email already exists");
        }
        Role defaultRole = roles.findByName("SALES_REP")
                .orElseThrow(() -> new NotFoundException("Default role not found"));
        User user = new User(request.fullName().trim(), email, passwordEncoder.encode(request.password()));
        user.setPhone(clean(request.phone()));
        user.setRoles(Set.of(defaultRole));
        users.save(user);
        return issue(user);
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
                user.getRoles().stream().map(role -> role.getName()).sorted().toList(),
                user.getPhone(),
                user.getProfilePictureUrl()
        );
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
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
