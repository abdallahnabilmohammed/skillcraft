package com.skillcraft.course.dto;

public record QuestionOptionResponse(
        Long id,
        String optionText,
        boolean correct,
        int displayOrder
) {
}
