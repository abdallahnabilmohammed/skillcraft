package com.skillcraft.course.dto;

import com.skillcraft.course.CoursePublicationStatus;
import com.skillcraft.course.CourseVersionApprovalStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record InstructorCourseSummaryResponse(
        Long courseId,
        CoursePublicationStatus publicationStatus,
        boolean hasEverBeenPublished,
        Long currentPublishedVersionId,
        Long latestVersionId,
        int latestVersionNumber,
        CourseVersionApprovalStatus latestApprovalStatus,
        String name,
        String categoryName,
        int difficultyLevel,
        String courseImageUrl,
        BigDecimal averageRating,
        int ratingCount,
        long lessonCount,
        Instant publishedAt,
        Instant unpublishedAt,
        Instant updatedAt
) {
}
