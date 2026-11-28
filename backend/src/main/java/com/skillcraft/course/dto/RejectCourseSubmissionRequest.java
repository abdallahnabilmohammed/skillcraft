package com.skillcraft.course.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectCourseSubmissionRequest(
        @NotBlank @Size(max = 1000) String reason
) {
}
