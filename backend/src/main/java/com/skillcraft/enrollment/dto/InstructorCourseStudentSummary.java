package com.skillcraft.enrollment.dto;

import com.skillcraft.enrollment.EnrollmentStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record InstructorCourseStudentSummary(
        Long enrollmentId,
        Long studentId,
        String studentName,
        String studentEmail,
        EnrollmentStatus status,
        boolean hasStarted,
        Integer activeCycleNumber,
        int currentCourseXp,
        BigDecimal progressPercentage,
        boolean finalBossUnlocked,
        boolean gradesLocked,
        Instant startedAt,
        Instant completedAt,
        Integer completedCourseXp
) {
}
