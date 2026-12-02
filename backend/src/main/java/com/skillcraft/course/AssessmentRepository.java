package com.skillcraft.course;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssessmentRepository extends JpaRepository<Assessment, Long> {

    List<Assessment> findByCourseVersionId(Long courseVersionId);

    List<Assessment> findByCourseVersionIdIn(Collection<Long> courseVersionIds);

    List<Assessment> findByCourseVersionIdAndAssessmentTypeOrderByModelSlotAsc(
            Long courseVersionId,
            AssessmentType assessmentType
    );

    Optional<Assessment> findByLessonIdAndAssessmentType(Long lessonId, AssessmentType assessmentType);

    Optional<Assessment> findByCourseVersionIdAndLessonKeyAndAssessmentType(
            Long courseVersionId,
            UUID lessonKey,
            AssessmentType assessmentType
    );

    Optional<Assessment> findByCourseVersionIdAndAssessmentTypeAndModelSlot(
            Long courseVersionId,
            AssessmentType assessmentType,
            Byte modelSlot
    );

    List<Assessment> findByLessonId(Long lessonId);

    void deleteByCourseVersionId(Long courseVersionId);
}
