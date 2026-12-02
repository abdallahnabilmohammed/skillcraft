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
import org.springframework.transaction.annotation.Transactional;

public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {

    @EntityGraph(attributePaths = {"user"})
    Optional<UserSession> findWithUserById(UUID id);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE dbo.user_sessions
               SET last_activity_at = :utcNow,
                   idle_expires_at = CASE
                       WHEN :candidateIdleUtc > absolute_expires_at THEN absolute_expires_at
                       ELSE :candidateIdleUtc
                   END
             WHERE id = :sessionId
               AND revoked_at IS NULL
               AND last_activity_at < :thresholdUtc
            """, nativeQuery = true)
    int slideActivityIfStale(
            @Param("sessionId") UUID sessionId,
            @Param("utcNow") LocalDateTime utcNow,
            @Param("candidateIdleUtc") LocalDateTime candidateIdleUtc,
            @Param("thresholdUtc") LocalDateTime thresholdUtc
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE UserSession s
               SET s.revokedAt = :now,
                   s.revocationReason = :reason
             WHERE s.user.id = :userId
               AND s.revokedAt IS NULL
            """)
    int revokeAllActiveByUserId(
            @Param("userId") Long userId,
            @Param("reason") SessionRevocationReason reason,
            @Param("now") Instant now
    );
}
