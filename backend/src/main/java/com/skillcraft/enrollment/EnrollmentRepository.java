package com.skillcraft.enrollment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    @EntityGraph(attributePaths = {"student", "course", "course.instructor"})
    Optional<Enrollment> findDetailedById(Long id);

    @EntityGraph(attributePaths = {"student", "course", "course.instructor"})
    Optional<Enrollment> findDetailedByStudentIdAndCourseId(Long studentId, Long courseId);

    boolean existsByStudentIdAndCourseIdAndStatusIn(Long studentId, Long courseId, Collection<EnrollmentStatus> statuses);

    /**
     * FR-LIST-01..02: My Adventures (NOT_STARTED + IN_PROGRESS) sorted alphabetically A-Z by course title.
     */
    @Query(
            value = """
                    SELECT e
                      FROM Enrollment e
                      JOIN FETCH e.course c
                      JOIN FETCH c.instructor i
                      JOIN CourseVersion cv ON cv.id = c.currentPublishedVersionId
                     WHERE e.student.id = :studentId
                       AND e.status IN :statuses
                     ORDER BY cv.name ASC, e.id ASC
                    """,
            countQuery = """
                    SELECT COUNT(e)
                      FROM Enrollment e
                     WHERE e.student.id = :studentId
                       AND e.status IN :statuses
                    """
    )
    Page<Enrollment> findStudentAdventuresAlphabetical(
            @Param("studentId") Long studentId,
            @Param("statuses") Collection<EnrollmentStatus> statuses,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"course", "course.instructor"})
    Page<Enrollment> findByStudentIdAndStatusInOrderByUpdatedAtDesc(
            Long studentId,
            Collection<EnrollmentStatus> statuses,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"course", "course.instructor"})
    Page<Enrollment> findByStudentIdAndStatusOrderByCompletedAtDesc(
            Long studentId,
            EnrollmentStatus status,
            Pageable pageable
    );

    /**
     * FR-INST-02: Instructor's pending enrollment requests queue (oldest first).
     */
    @Query(
            value = """
                    SELECT e
                      FROM Enrollment e
                      JOIN FETCH e.student s
                      JOIN FETCH e.course c
                     WHERE c.instructor.id = :instructorId
                       AND e.status = com.skillcraft.enrollment.EnrollmentStatus.PENDING
                       AND (:courseId IS NULL OR c.id = :courseId)
                     ORDER BY e.updatedAt ASC
                    """,
            countQuery = """
                    SELECT COUNT(e)
                      FROM Enrollment e
                      JOIN e.course c
                     WHERE c.instructor.id = :instructorId
                       AND e.status = com.skillcraft.enrollment.EnrollmentStatus.PENDING
                       AND (:courseId IS NULL OR c.id = :courseId)
                    """
    )
    Page<Enrollment> findInstructorPendingRequests(
            @Param("instructorId") Long instructorId,
            @Param("courseId") Long courseId,
            Pageable pageable
    );

    /**
     * FR-INST-03: Instructor course roster of enrolled students (NOT_STARTED, IN_PROGRESS, COMPLETED).
     */
    @Query(
            value = """
                    SELECT e
                      FROM Enrollment e
                      JOIN FETCH e.student s
                      JOIN FETCH e.course c
                     WHERE c.id = :courseId
                       AND c.instructor.id = :instructorId
                       AND e.status IN :statuses
                     ORDER BY s.displayName ASC, e.id ASC
                    """,
            countQuery = """
                    SELECT COUNT(e)
                      FROM Enrollment e
                      JOIN e.course c
                     WHERE c.id = :courseId
                       AND c.instructor.id = :instructorId
                       AND e.status IN :statuses
                    """
    )
    Page<Enrollment> findInstructorCourseStudents(
            @Param("courseId") Long courseId,
            @Param("instructorId") Long instructorId,
            @Param("statuses") Collection<EnrollmentStatus> statuses,
            Pageable pageable
    );

    List<Enrollment> findByStudentIdAndCourseIdIn(Long studentId, Collection<Long> courseIds);
}
