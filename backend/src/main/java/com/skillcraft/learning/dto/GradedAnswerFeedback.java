package com.skillcraft.learning.dto;

public record GradedAnswerFeedback(
        Long questionId,
        Long selectedOptionId,
        boolean correct
) {
}
