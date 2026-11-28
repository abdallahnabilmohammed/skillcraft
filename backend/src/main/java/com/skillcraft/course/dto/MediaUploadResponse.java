package com.skillcraft.course.dto;

import com.skillcraft.media.MediaCategory;
import com.skillcraft.media.MediaFile;
import java.util.UUID;

public record MediaUploadResponse(
        UUID publicId,
        MediaCategory category,
        String originalFilename,
        String mimeType,
        long sizeBytes,
        String url
) {
    public static MediaUploadResponse from(MediaFile media) {
        return new MediaUploadResponse(
                media.getPublicId(),
                media.getMediaCategory(),
                media.getOriginalFilename(),
                media.getMimeType(),
                media.getSizeBytes(),
                "/api/v1/media/files/" + media.getPublicId()
        );
    }
}
