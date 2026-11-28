package com.skillcraft.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentProfileRepository extends JpaRepository<StudentProfile, Long> {

    @EntityGraph(attributePaths = {"avatarMedia"})
    Optional<StudentProfile> findWithAvatarByUserId(Long userId);
}
