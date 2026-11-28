package com.skillcraft.course.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record UpsertFinalBossModelRequest(
        @NotEmpty List<@Valid QuestionInput> questions
) {
}
