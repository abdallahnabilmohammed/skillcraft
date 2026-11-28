package com.skillcraft.xp;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentActivityXpStateRepository extends JpaRepository<StudentActivityXpState, Long> {

    Optional<StudentActivityXpState> findByStudentIdAndCourseIdAndActivityTypeAndLessonKey(
            Long studentId,
            Long courseId,
            XpActivityType activityType,
            UUID lessonKey
    );

    Optional<StudentActivityXpState> findByStudentIdAndCourseIdAndActivityTypeAndLessonKeyIsNull(
            Long studentId,
            Long courseId,
            XpActivityType activityType
    );
}
