package com.skillcraft.learning.dto;

public record ClassroomMaterialView(
        Long materialId,
        String title,
        String description,
        int displayOrder,
        String originalFilename,
        String mimeType,
        long sizeBytes,
        String downloadUrl
) {
}
