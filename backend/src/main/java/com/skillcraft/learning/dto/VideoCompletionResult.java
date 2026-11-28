package com.skillcraft.learning.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record VideoCompletionResult(
        UUID lessonKey,
        boolean alreadyCompleted,
        int profileXpDelta,
        int currentCourseXp,
        int totalRequiredLessonXp,
        BigDecimal progressPercentage,
        boolean finalBossUnlocked,
        Instant completedAt
) {
}
