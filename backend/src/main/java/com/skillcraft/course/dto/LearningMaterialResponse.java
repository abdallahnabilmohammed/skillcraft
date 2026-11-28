package com.skillcraft.course.dto;

import java.util.UUID;

public record LearningMaterialResponse(
        Long id,
        String title,
        String description,
        int displayOrder,
        UUID mediaPublicId,
        String originalFilename,
        String mimeType,
        long sizeBytes,
        String url
) {
}
