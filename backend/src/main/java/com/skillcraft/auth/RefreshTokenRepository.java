package com.skillcraft.auth;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    @EntityGraph(attributePaths = {"session", "session.user"})
    Optional<RefreshToken> findWithSessionAndUserByTokenHash(String tokenHash);

    @Modifying(clearAutomatically = false, flushAutomatically = true)
    @Query(value = """
            UPDATE dbo.refresh_tokens
               SET used_at = :utcNow
             WHERE id = :tokenId
               AND used_at IS NULL
               AND revoked_at IS NULL
            """, nativeQuery = true)
    int markUsedAtomically(
            @Param("tokenId") Long tokenId,
            @Param("utcNow") LocalDateTime utcNow
    );

    @Query(value = """
            SELECT CASE WHEN used_at IS NOT NULL THEN CAST(1 AS BIT) ELSE CAST(0 AS BIT) END
              FROM dbo.refresh_tokens
             WHERE id = :tokenId
            """, nativeQuery = true)
    Boolean isMarkedUsedInDb(@Param("tokenId") Long tokenId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE RefreshToken rt
               SET rt.revokedAt = :now
             WHERE rt.session.id = :sessionId
               AND rt.revokedAt IS NULL
            """)
    int revokeAllBySessionId(@Param("sessionId") UUID sessionId, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE RefreshToken rt
               SET rt.revokedAt = :now
             WHERE rt.session.user.id = :userId
               AND rt.revokedAt IS NULL
            """)
    int revokeAllByUserId(@Param("userId") Long userId, @Param("now") Instant now);
}
