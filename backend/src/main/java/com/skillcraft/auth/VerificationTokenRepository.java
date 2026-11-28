package com.skillcraft.auth;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VerificationTokenRepository extends JpaRepository<VerificationToken, Long> {

    @EntityGraph(attributePaths = {"user"})
    Optional<VerificationToken> findWithUserByTokenHashAndTokenType(String tokenHash, VerificationTokenType tokenType);

    Optional<VerificationToken> findTopByUserIdAndTokenTypeOrderByCreatedAtDesc(Long userId, VerificationTokenType tokenType);

    long countByUserIdAndTokenTypeAndCreatedAtAfter(Long userId, VerificationTokenType tokenType, Instant since);

    long countByRequestedIpAndTokenTypeAndCreatedAtAfter(String requestedIp, VerificationTokenType tokenType, Instant since);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE VerificationToken t
               SET t.invalidatedAt = :now
             WHERE t.user.id = :userId
               AND t.tokenType = :tokenType
               AND t.usedAt IS NULL
               AND t.invalidatedAt IS NULL
            """)
    int invalidateActiveTokens(
            @Param("userId") Long userId,
            @Param("tokenType") VerificationTokenType tokenType,
            @Param("now") Instant now
    );

    void deleteByUserId(Long userId);
}
