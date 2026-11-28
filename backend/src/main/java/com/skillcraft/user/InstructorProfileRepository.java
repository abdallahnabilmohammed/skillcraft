package com.skillcraft.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InstructorProfileRepository extends JpaRepository<InstructorProfile, Long> {

    @EntityGraph(attributePaths = {"avatarMedia"})
    Optional<InstructorProfile> findWithAvatarByUserId(Long userId);
}
