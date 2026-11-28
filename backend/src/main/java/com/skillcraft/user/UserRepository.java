package com.skillcraft.user;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailNormalized(String emailNormalized);

    boolean existsByEmailNormalized(String emailNormalized);

    boolean existsByRole(UserRole role);

    long countByRole(UserRole role);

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
