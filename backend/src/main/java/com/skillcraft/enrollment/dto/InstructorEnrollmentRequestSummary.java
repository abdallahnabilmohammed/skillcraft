package com.skillcraft.enrollment.dto;

import com.skillcraft.enrollment.EnrollmentStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record InstructorEnrollmentRequestSummary(
        Long enrollmentId,
        Long courseId,
        String courseName,
        Long studentId,
        String studentName,
        String studentEmail,
        EnrollmentStatus status,
        boolean returningStudent,
        int preservedCourseXp,
        BigDecimal preservedProgressPercentage,
        Instant requestedAt
) {
}
