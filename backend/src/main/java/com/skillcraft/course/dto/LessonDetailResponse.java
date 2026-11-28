package com.skillcraft.course.dto;

import com.skillcraft.course.ExternalVideoProvider;
import com.skillcraft.course.VideoSourceType;
import java.util.UUID;

public record LessonDetailResponse(
        Long id,
        UUID lessonKey,
        String title,
        String description,
        int displayOrder,
        VideoSourceType videoSourceType,
        UUID videoMediaPublicId,
        String videoUrl,
        ExternalVideoProvider externalVideoProvider,
        String externalVideoId,
        String externalVideoEmbedUrl,
        AssessmentDetailResponse lessonCheck,
        AssessmentDetailResponse lessonExercise
) {
}
