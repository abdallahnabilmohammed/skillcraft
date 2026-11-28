package com.skillcraft.user;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InstructorApplicationRepository extends JpaRepository<InstructorApplication, Long> {

    @EntityGraph(attributePaths = {"instructor"})
    Page<InstructorApplication> findByStatusOrderBySubmittedAtAsc(ApplicationStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"instructor"})
    Optional<InstructorApplication> findWithInstructorById(Long id);

    Optional<InstructorApplication> findTopByInstructorIdOrderBySubmittedAtDesc(Long instructorUserId);

    boolean existsByInstructorIdAndStatus(Long instructorUserId, ApplicationStatus status);

    void deleteByInstructorId(Long instructorUserId);
}
