package com.skillcraft.exam.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * FR-EXAM-11: Student Final Boss status view NEVER exposes failed attempt history.
 */
public record FinalBossStatusResponse(
        Long courseId,
        boolean completed,
        boolean unlocked,
        Integer activeCycleNumber,
        int attemptsUsedInActiveCycle,
        int attemptsRemainingInActiveCycle,
        int questionsPerModel,
        BigDecimal passingPercentage,
        boolean hasInProgressAttempt,
        Long inProgressAttemptId,
        Long completedPassingAttemptId,
        Integer completedCourseXp,
        Instant completedAt
) {
}
