package com.skillcraft.exam.dto;

public record IncorrectAnswerReviewItem(
        Long questionId,
        String questionText,
        Long selectedOptionId,
        String selectedOptionText
) {
}
