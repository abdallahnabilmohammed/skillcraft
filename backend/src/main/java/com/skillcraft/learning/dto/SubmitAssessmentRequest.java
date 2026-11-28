package com.skillcraft.learning.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record SubmitAssessmentRequest(
        @NotEmpty List<@Valid AnswerSubmissionInput> answers
) {
}
