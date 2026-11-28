package com.skillcraft.course.dto;

import com.skillcraft.course.VideoSourceType;
import java.util.UUID;

public record PublicLessonSummaryResponse(
        UUID lessonKey,
        String title,
        String description,
        int displayOrder,
        VideoSourceType videoSourceType
) {
}
