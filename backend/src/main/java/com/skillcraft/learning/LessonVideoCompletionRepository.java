package com.skillcraft.learning;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LessonVideoCompletionRepository extends JpaRepository<LessonVideoCompletion, Long> {

    boolean existsByEnrollmentCycleIdAndLessonKey(Long enrollmentCycleId, UUID lessonKey);

    List<LessonVideoCompletion> findByEnrollmentCycleId(Long enrollmentCycleId);
}
