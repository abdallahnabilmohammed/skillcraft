package com.skillcraft.course.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateCourseVersionMetadataRequest(
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Size(max = 20000) String description,
        @NotNull Integer categoryId,
        @NotBlank @Size(max = 500) String targetAudience,
        @NotNull @Min(1) @Max(5) Integer difficultyLevel
) {
}
