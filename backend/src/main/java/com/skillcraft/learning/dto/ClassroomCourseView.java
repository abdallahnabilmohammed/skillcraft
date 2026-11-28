package com.skillcraft.learning.dto;

import com.skillcraft.enrollment.EnrollmentStatus;
import java.math.BigDecimal;
import java.util.List;

public record ClassroomCourseView(
        Long enrollmentId,
        Long courseId,
        Long courseVersionId,
        int versionNumber,
        String courseName,
        String courseDescription,
        String categoryName,
        int difficultyLevel,
        String courseImageUrl,
        String instructorName,
        EnrollmentStatus enrollmentStatus,
        Integer activeCycleNumber,
        int finalBossAttemptsUsed,
        int currentCourseXp,
        int totalRequiredLessonXp,
        BigDecimal progressPercentage,
        boolean finalBossUnlocked,
        boolean gradesLocked,
        List<ClassroomLessonView> lessons,
        List<ClassroomMaterialView> materials
) {
}
