package com.skillcraft.course.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PublicCourseDetailResponse(
        Long courseId,
        int versionNumber,
        String name,
        String description,
        CategoryResponse category,
        String targetAudience,
        int difficultyLevel,
        String courseImageUrl,
        Long instructorId,
        String instructorName,
        String instructorBio,
        int lessonCount,
        int materialCount,
        int totalRequiredLessonXp,
        BigDecimal averageRating,
        int ratingCount,
        Instant publishedAt,
        boolean favorited,
        List<PublicLessonSummaryResponse> syllabus
) {
}
