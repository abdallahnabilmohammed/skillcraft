package com.skillcraft.course.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QuestionOptionInput(
        @NotBlank @Size(max = 1000) String optionText,
        boolean correct
) {
}
