package com.skillcraft.gradebook.dto;

import com.skillcraft.enrollment.EnrollmentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record StudentGradebookResponse(
        Long enrollmentId,
        Long courseId,
        Long studentId,
        String studentName,
        String studentEmail,
        EnrollmentStatus enrollmentStatus,
        Integer activeCycleNumber,
        int currentCourseXp,
        BigDecimal progressPercentage,
        boolean finalBossUnlocked,
        boolean gradesLocked,
        Instant startedAt,
        Instant completedAt,
        List<InstructorAttemptGradeItem> activeCycleAttempts,
        List<GradeAuditLogResponse> auditLogs
) {
}
