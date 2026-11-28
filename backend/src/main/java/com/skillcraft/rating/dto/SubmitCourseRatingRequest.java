package com.skillcraft.rating.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record SubmitCourseRatingRequest(
        @NotNull @Min(1) @Max(10) Integer rating
) {
}
