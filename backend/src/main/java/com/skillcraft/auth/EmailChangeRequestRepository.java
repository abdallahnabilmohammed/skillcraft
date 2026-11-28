package com.skillcraft.auth;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailChangeRequestRepository extends JpaRepository<EmailChangeRequest, Long> {

    @EntityGraph(attributePaths = {"user"})
    Optional<EmailChangeRequest> findWithUserByTokenHash(String tokenHash);

    Optional<EmailChangeRequest> findByUserIdAndStatus(Long userId, EmailChangeStatus status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE EmailChangeRequest r
               SET r.status = com.skillcraft.auth.EmailChangeStatus.EXPIRED,
                   r.completedAt = :now
             WHERE r.status = com.skillcraft.auth.EmailChangeStatus.PENDING
               AND r.expiresAt <= :now
               AND (r.user.id = :userId OR r.newEmailNormalized = :newEmailNormalized)
            """)
    int expireStalePendingRequests(
            @Param("userId") Long userId,
            @Param("newEmailNormalized") String newEmailNormalized,
            @Param("now") Instant now
    );
}
