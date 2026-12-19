package com.distribumind.modules.auth.infrastructure.persistence.repository;

import com.distribumind.modules.auth.domain.model.RefreshToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    boolean existsByTokenHashAndUserIdAndRevokedAtIsNullAndExpiresAtAfter(String tokenHash, UUID userId, Instant now);

    @Modifying
    @Query(value = """
            WITH RECURSIVE chain AS (
                SELECT id,replaced_by FROM refresh_tokens WHERE token_hash = :hash AND user_id = :userId
                UNION SELECT t.id,t.replaced_by FROM refresh_tokens t JOIN chain c ON c.replaced_by = t.id
                WHERE t.user_id = :userId
            )
            UPDATE refresh_tokens SET revoked_at = :now WHERE id IN (SELECT id FROM chain) AND revoked_at IS NULL
            """, nativeQuery = true)
    int revokeSessionChain(@Param("hash") String hash, @Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Query("""
            update RefreshToken token
            set token.revokedAt = :revokedAt
            where token.user.id = :userId
              and token.revokedAt is null
            """)
    int revokeAllActiveByUserId(
            @Param("userId") UUID userId,
            @Param("revokedAt") Instant revokedAt
    );
}
