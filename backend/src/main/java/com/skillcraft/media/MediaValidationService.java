package com.skillcraft.media;

import com.skillcraft.exception.DomainExceptions;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.tika.Tika;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MediaValidationService {

    private static final long MAX_IMAGE_BYTES = 5L * 1024L * 1024L;       // 5 MB
    private static final long MAX_VIDEO_BYTES = 500L * 1024L * 1024L;     // 500 MB
    private static final long MAX_MATERIAL_BYTES = 25L * 1024L * 1024L;   // 25 MB

    private static final Map<String, Set<String>> IMAGE_MIME_BY_EXT = Map.of(
            "jpg", Set.of("image/jpeg"),
            "jpeg", Set.of("image/jpeg"),
            "png", Set.of("image/png"),
            "webp", Set.of("image/webp")
    );

    private static final Map<String, Set<String>> VIDEO_MIME_BY_EXT = Map.of(
            "mp4", Set.of("video/mp4", "video/quicktime"),
            "webm", Set.of("video/webm", "video/x-matroska")
    );

    private static final Map<String, Set<String>> MATERIAL_MIME_BY_EXT = Map.of(
            "pdf", Set.of("application/pdf"),
            "docx", Set.of("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/zip", "application/x-tika-ooxml"),
            "pptx", Set.of("application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/zip", "application/x-tika-ooxml"),
            "zip", Set.of("application/zip")
    );

    private final Tika tika = new Tika();

    public ValidatedMedia validate(MultipartFile file, MediaCategory category) {
        if (file == null || file.isEmpty()) {
            throw DomainExceptions.badRequest("EMPTY_FILE", "Uploaded file must not be empty.");
        }

        long maxSize = switch (category) {
            case PROFILE_IMAGE, COURSE_IMAGE -> MAX_IMAGE_BYTES;
            case COURSE_VIDEO -> MAX_VIDEO_BYTES;
            case LEARNING_MATERIAL -> MAX_MATERIAL_BYTES;
        };

        if (file.getSize() <= 0 || file.getSize() > maxSize) {
            throw DomainExceptions.badRequest(
                    "FILE_SIZE_EXCEEDED",
                    "Uploaded file exceeds maximum allowed size for " + category.name() + "."
            );
        }

        String originalName = sanitizeFilename(file.getOriginalFilename());
        String ext = extractExtension(originalName);
        Map<String, Set<String>> allowedMimes = switch (category) {
            case PROFILE_IMAGE, COURSE_IMAGE -> IMAGE_MIME_BY_EXT;
            case COURSE_VIDEO -> VIDEO_MIME_BY_EXT;
            case LEARNING_MATERIAL -> MATERIAL_MIME_BY_EXT;
        };

        Set<String> expectedMimes = allowedMimes.get(ext);
        if (expectedMimes == null) {
            throw DomainExceptions.badRequest(
                    "UNSUPPORTED_FILE_FORMAT",
                    "Unsupported file extension '." + ext + "' for " + category.name() + "."
            );
        }

        String detectedMime;
        try (InputStream is = new BufferedInputStream(file.getInputStream())) {
            detectedMime = tika.detect(is, originalName).toLowerCase(Locale.ROOT);
        } catch (IOException ex) {
            throw DomainExceptions.badRequest("UNREADABLE_FILE", "Could not inspect uploaded file.");
        }

        if (!expectedMimes.contains(detectedMime)) {
            throw DomainExceptions.badRequest(
                    "INVALID_FILE_CONTENT",
                    "Uploaded file content does not match the declared ." + ext + " format."
            );
        }

        return new ValidatedMedia(originalName, ext, detectedMime, file.getSize());
    }

    private static String sanitizeFilename(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return "upload";
        }
        String base = rawName.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        String cleaned = base.trim();
        return cleaned.length() <= 255 ? cleaned : cleaned.substring(cleaned.length() - 255);
    }

    private static String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot <= 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public record ValidatedMedia(
            String originalFilename,
            String extension,
            String mimeType,
            long sizeBytes
    ) {
    }
}
