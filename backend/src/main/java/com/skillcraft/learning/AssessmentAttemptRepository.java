package com.skillcraft.learning;

import com.skillcraft.course.AssessmentType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssessmentAttemptRepository extends JpaRepository<AssessmentAttempt, Long> {

    @Query("""
            SELECT COALESCE(MAX(a.attemptNumber), 0)
              FROM AssessmentAttempt a
             WHERE a.enrollmentCycle.id = :cycleId
               AND a.assessmentType = :assessmentType
               AND a.lessonKey = :lessonKey
            """)
    int findMaxLessonAttemptNumber(
            @Param("cycleId") Long cycleId,
            @Param("assessmentType") AssessmentType assessmentType,
            @Param("lessonKey") UUID lessonKey
    );

    boolean existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
            Long enrollmentCycleId,
            AssessmentType assessmentType,
            UUID lessonKey
    );

    List<AssessmentAttempt> findByEnrollmentCycleIdAndStatus(Long enrollmentCycleId, AttemptStatus status);

    List<AssessmentAttempt> findByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyOrderBySubmittedAtDescIdDesc(
            Long enrollmentCycleId,
            AssessmentType assessmentType,
            UUID lessonKey
    );

    Optional<AssessmentAttempt> findByEnrollmentCycleIdAndAssessmentTypeAndStatus(
            Long enrollmentCycleId,
            AssessmentType assessmentType,
            AttemptStatus status
    );

    List<AssessmentAttempt> findByEnrollmentIdAndAssessmentTypeOrderBySubmittedAtDesc(
            Long enrollmentId,
            AssessmentType assessmentType
    );

    @EntityGraph(attributePaths = {"enrollment", "enrollment.student", "enrollment.course", "enrollment.course.instructor", "enrollmentCycle", "courseVersion", "assessment"})
    Optional<AssessmentAttempt> findDetailedById(Long id);
}
