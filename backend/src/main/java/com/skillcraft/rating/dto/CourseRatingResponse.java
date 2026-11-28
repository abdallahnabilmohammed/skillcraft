package com.skillcraft.rating.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record CourseRatingResponse(
        Long ratingId,
        Long courseId,
        int rating,
        BigDecimal courseAverageRating,
        int courseRatingCount,
        Instant createdAt
) {
}
