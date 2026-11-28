package com.skillcraft.course.dto;

import com.skillcraft.course.QuestionType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record QuestionInput(
        @NotNull QuestionType questionType,
        @NotBlank @Size(max = 2000) String questionText,
        @NotEmpty @Size(min = 2, max = 10) List<@Valid QuestionOptionInput> options
) {
}
