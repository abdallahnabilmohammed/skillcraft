package com.skillcraft.course.dto;

import com.skillcraft.course.QuestionType;
import java.util.List;

public record QuestionResponse(
        Long id,
        QuestionType questionType,
        String questionText,
        int displayOrder,
        List<QuestionOptionResponse> options
) {
}
