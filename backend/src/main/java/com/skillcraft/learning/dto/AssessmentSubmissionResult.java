package com.skillcraft.learning.dto;

import com.skillcraft.course.AssessmentType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AssessmentSubmissionResult(
        Long attemptId,
        AssessmentType assessmentType,
        UUID lessonKey,
        int attemptNumber,
        boolean reviewPractice,
        int totalQuestions,
        int correctCount,
        int passingCorrectCount,
        BigDecimal scorePercentage,
        boolean passed,
        int profileXpDelta,
        boolean exerciseUnlocked,
        int currentCourseXp,
        int totalRequiredLessonXp,
        BigDecimal progressPercentage,
        boolean finalBossUnlocked,
        Instant submittedAt,
        List<GradedAnswerFeedback> feedback
) {
}
