package com.skillcraft.course.dto;

import com.skillcraft.course.CoursePublicationStatus;
import com.skillcraft.course.CourseVersionApprovalStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CourseVersionDetailResponse(
        Long courseId,
        Long versionId,
        int versionNumber,
        CoursePublicationStatus publicationStatus,
        CourseVersionApprovalStatus approvalStatus,
        boolean hasEverBeenPublished,
        String name,
        String description,
        CategoryResponse category,
        String targetAudience,
        int difficultyLevel,
        UUID courseImagePublicId,
        String courseImageUrl,
        int totalRequiredLessonXp,
        Long instructorId,
        String instructorName,
        Instant submittedAt,
        Instant reviewedAt,
        String rejectionReason,
        Instant createdAt,
        Instant updatedAt,
        List<LessonDetailResponse> lessons,
        List<LearningMaterialResponse> materials,
        FinalBossConfigResponse finalBossConfig,
        List<AssessmentDetailResponse> finalBossModels
) {
}
