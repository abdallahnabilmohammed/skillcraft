package com.skillcraft.learning.dto;

import com.skillcraft.course.QuestionType;
import java.util.List;

public record StudentQuestionView(
        Long questionId,
        QuestionType questionType,
        String questionText,
        int displayOrder,
        List<StudentOptionView> options
) {
}
