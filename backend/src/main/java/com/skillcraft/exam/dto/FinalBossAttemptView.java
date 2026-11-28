package com.skillcraft.exam.dto;

import com.skillcraft.learning.dto.StudentQuestionView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record FinalBossAttemptView(
        Long attemptId,
        Long courseId,
        int cycleNumber,
        int attemptNumber,
        int attemptsRemainingAfterThis,
        int totalQuestions,
        BigDecimal passingPercentage,
        Instant startedAt,
        List<StudentQuestionView> questions
) {
}
