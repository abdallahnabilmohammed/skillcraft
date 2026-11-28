package com.skillcraft.gradebook.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record EditGradeRequest(
        @NotNull @Min(0) Integer newCorrectCount,
        @Size(max = 1000) String reason
) {
}
