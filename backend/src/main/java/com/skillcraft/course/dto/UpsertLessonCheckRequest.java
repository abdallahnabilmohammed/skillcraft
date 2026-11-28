package com.skillcraft.course.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record UpsertLessonCheckRequest(
        @NotEmpty @Size(min = 5, max = 5) List<@Valid QuestionInput> questions
) {
}
