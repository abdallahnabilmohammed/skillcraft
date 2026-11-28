package com.skillcraft.learning.dto;

import jakarta.validation.constraints.NotNull;

public record AnswerSubmissionInput(
        @NotNull Long questionId,
        Long selectedOptionId
) {
}
