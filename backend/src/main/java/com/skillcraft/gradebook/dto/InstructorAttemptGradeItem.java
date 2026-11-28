package com.skillcraft.gradebook.dto;

import com.skillcraft.course.AssessmentType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record InstructorAttemptGradeItem(
        Long attemptId,
        AssessmentType assessmentType,
        UUID lessonKey,
        Integer modelSlot,
        int attemptNumber,
        boolean reviewPractice,
        int totalQuestions,
        int autoCorrectCount,
        int effectiveCorrectCount,
        BigDecimal effectiveScorePercentage,
        boolean passed,
        boolean gradeOverridden,
        boolean editable,
        Instant submittedAt
) {
}
