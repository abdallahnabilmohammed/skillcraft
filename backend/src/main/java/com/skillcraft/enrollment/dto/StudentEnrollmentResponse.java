package com.skillcraft.enrollment.dto;

import com.skillcraft.course.CoursePublicationStatus;
import com.skillcraft.enrollment.EnrollmentStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record StudentEnrollmentResponse(
        Long enrollmentId,
        Long courseId,
        String courseName,
        String categoryName,
        int difficultyLevel,
        String courseImageUrl,
        CoursePublicationStatus coursePublicationStatus,
        Long instructorId,
        String instructorName,
        EnrollmentStatus status,
        boolean hasStarted,
        Integer activeCycleNumber,
        int currentCourseXp,
        int totalRequiredLessonXp,
        BigDecimal progressPercentage,
        boolean finalBossUnlocked,
        boolean gradesLocked,
        Instant startedAt,
        Instant completedAt,
        Integer completedCourseXp,
        Instant updatedAt
) {
}
