package com.skillcraft.user;

import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailNormalized(String emailNormalized);

    boolean existsByEmailNormalized(String emailNormalized);

    boolean existsByRole(UserRole role);

    long countByRole(UserRole role);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE dbo.users
               SET failed_login_attempts = CASE
                       WHEN locked_until IS NOT NULL AND locked_until <= :utcNow THEN CAST(1 AS TINYINT)
                       WHEN failed_login_attempts + 1 >= :maxAttempts THEN CAST(:maxAttempts AS TINYINT)
                       ELSE CAST(failed_login_attempts + 1 AS TINYINT)
                   END,
                   locked_until = CASE
                       WHEN locked_until IS NOT NULL AND locked_until <= :utcNow THEN NULL
                       WHEN failed_login_attempts + 1 >= :maxAttempts THEN :lockUntilUtc
                       ELSE locked_until
                   END,
                   version = version + 1,
                   updated_at = :utcNow
             WHERE id = :userId
               AND (locked_until IS NULL OR locked_until <= :utcNow)
            """, nativeQuery = true)
    int recordFailedLoginAttemptAtomically(
            @Param("userId") Long userId,
            @Param("utcNow") LocalDateTime utcNow,
            @Param("maxAttempts") int maxAttempts,
            @Param("lockUntilUtc") LocalDateTime lockUntilUtc
    );

    @Modifying(clearAutomatically = false, flushAutomatically = true)
    @Query(value = """
            UPDATE dbo.users
               SET failed_login_attempts = CAST(0 AS TINYINT),
                   locked_until = NULL,
                   version = version + 1,
                   updated_at = :utcNow
             WHERE id = :userId
               AND (failed_login_attempts > 0 OR locked_until IS NOT NULL)
            """, nativeQuery = true)
    int clearLoginFailuresAtomically(
            @Param("userId") Long userId,
            @Param("utcNow") LocalDateTime utcNow
    );

    @Query("""
            SELECT u FROM User u
            WHERE (:q IS NULL OR LOWER(u.displayName) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR u.emailNormalized LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:role IS NULL OR u.role = :role)
              AND (:status IS NULL OR u.accountStatus = :status)
            """)
    Page<User> searchUsers(
            @Param("q") String q,
            @Param("role") UserRole role,
            @Param("status") AccountStatus status,
            Pageable pageable
    );
}
