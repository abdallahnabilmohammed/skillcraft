package com.skillcraft.exam.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record FinalBossSubmissionResult(
        Long attemptId,
        int cycleNumber,
        int attemptNumber,
        int totalQuestions,
        int correctCount,
        BigDecimal scorePercentage,
        BigDecimal passingPercentage,
        boolean passed,
        boolean courseCompleted,
        boolean cycleResetTriggered,
        Integer nextCycleNumber,
        int attemptsRemainingInCycle,
        int finalBossBonusXpAwarded,
        int currentCourseXp,
        BigDecimal progressPercentage,
        Integer updatedProfileLevel,
        long updatedCumulativeXp,
        Instant submittedAt,
        List<IncorrectAnswerReviewItem> incorrectAnswers
) {
}
