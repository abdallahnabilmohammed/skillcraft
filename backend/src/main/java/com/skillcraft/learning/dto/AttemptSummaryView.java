package com.skillcraft.learning.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record AttemptSummaryView(
        Long attemptId,
        int attemptNumber,
        boolean reviewPractice,
        int totalQuestions,
        int effectiveCorrectCount,
        BigDecimal effectiveScorePercentage,
        boolean passed,
        boolean gradeOverridden,
        Instant submittedAt
) {
}
