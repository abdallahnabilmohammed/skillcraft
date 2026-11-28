package com.skillcraft.course.dto;

import com.skillcraft.course.AssessmentType;
import java.util.List;
import java.util.UUID;

public record AssessmentDetailResponse(
        Long id,
        AssessmentType assessmentType,
        Long lessonId,
        UUID lessonKey,
        Integer modelSlot,
        Integer passingCorrectCount,
        List<QuestionResponse> questions
) {
}
