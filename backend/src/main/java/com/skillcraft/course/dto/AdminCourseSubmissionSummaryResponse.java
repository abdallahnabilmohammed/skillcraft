package com.skillcraft.course.dto;

import java.time.Instant;

public record AdminCourseSubmissionSummaryResponse(
        Long courseId,
        Long versionId,
        int versionNumber,
        boolean updateVersion,
        String name,
        String categoryName,
        int difficultyLevel,
        Long instructorId,
        String instructorName,
        String instructorEmail,
        long lessonCount,
        int totalRequiredLessonXp,
        Instant submittedAt
) {
}
