package com.skillcraft.learning.dto;

import com.skillcraft.course.AssessmentType;
import java.util.List;
import java.util.UUID;

public record StudentAssessmentView(
        Long assessmentId,
        AssessmentType assessmentType,
        UUID lessonKey,
        String lessonTitle,
        int totalQuestions,
        int passingCorrectCount,
        boolean reviewPracticeMode,
        List<StudentQuestionView> questions,
        List<AttemptSummaryView> recentAttempts
) {
}
