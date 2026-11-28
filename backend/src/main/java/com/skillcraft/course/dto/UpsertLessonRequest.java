package com.skillcraft.course.dto;

import com.skillcraft.course.VideoSourceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record UpsertLessonRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 2000) String description,
        @NotNull VideoSourceType videoSourceType,
        UUID videoMediaPublicId,
        @Size(max = 500) String externalVideoUrl
) {
}
