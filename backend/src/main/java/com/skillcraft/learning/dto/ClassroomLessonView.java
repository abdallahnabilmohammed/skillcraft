package com.skillcraft.learning.dto;

import com.skillcraft.course.ExternalVideoProvider;
import com.skillcraft.course.VideoSourceType;
import java.util.UUID;

public record ClassroomLessonView(
        Long lessonId,
        UUID lessonKey,
        String title,
        String description,
        int displayOrder,
        boolean unlocked,
        VideoSourceType videoSourceType,
        String videoStreamUrl,
        ExternalVideoProvider externalVideoProvider,
        String externalVideoEmbedUrl,
        boolean videoCompleted,
        boolean checkPassed,
        int checkQuestionCount,
        int checkPassingCorrectCount,
        boolean exerciseUnlocked,
        boolean exercisePassed,
        int exerciseQuestionCount,
        int exercisePassingCorrectCount,
        int lessonXpEarned
) {
}
