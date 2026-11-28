package com.skillcraft.course.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record CourseCatalogItemResponse(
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
        long lessonCount,
        int totalRequiredLessonXp,
        BigDecimal averageRating,
        int ratingCount,
        Instant publishedAt,
        boolean favorited
) {
}
