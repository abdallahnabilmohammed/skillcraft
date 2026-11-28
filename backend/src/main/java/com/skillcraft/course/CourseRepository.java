package com.skillcraft.course;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseRepository extends JpaRepository<Course, Long> {

    @EntityGraph(attributePaths = {"instructor"})
    Optional<Course> findWithInstructorById(Long id);

    @EntityGraph(attributePaths = {"instructor"})
    Page<Course> findByInstructorIdOrderByUpdatedAtDesc(Long instructorId, Pageable pageable);
}
