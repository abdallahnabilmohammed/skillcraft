package com.skillcraft.media;

import com.skillcraft.exception.DomainExceptions;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.tika.Tika;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MediaValidationService {

    public static final long MAX_IMAGE_BYTES = 5L * 1024L * 1024L;       // 5 MB
    public static final long MAX_VIDEO_BYTES = 500L * 1024L * 1024L;     // 500 MB
    public static final long MAX_MATERIAL_BYTES = 25L * 1024L * 1024L;   // 25 MB
    private static final int MAX_OOXML_ZIP_ENTRIES = 2_000;

    private static final String DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String PPTX_MIME = "application/vnd.openxmlformats-officedocument.presentationml.presentation";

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
            "docx", Set.of(DOCX_MIME, "application/zip", "application/x-tika-ooxml"),
            "pptx", Set.of(PPTX_MIME, "application/zip", "application/x-tika-ooxml"),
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

        // M5.4: Inspect pure magic bytes without filename hints to prevent extension-spoofing
        String detectedMime;
        try (InputStream is = new BufferedInputStream(file.getInputStream())) {
            detectedMime = tika.detect(is).toLowerCase(Locale.ROOT);
        } catch (IOException ex) {
            throw DomainExceptions.badRequest("UNREADABLE_FILE", "Could not inspect uploaded file.");
        }

        if (!expectedMimes.contains(detectedMime)) {
            throw DomainExceptions.badRequest(
                    "INVALID_FILE_CONTENT",
                    "Uploaded file content does not match the declared ." + ext + " format."
            );
        }

        // M5.4: Verify real OOXML archive structure for .docx and .pptx (blocks arbitrary renamed ZIP/JAR files)
        String resolvedMime = detectedMime;
        if ("docx".equals(ext)) {
            verifyOoxmlStructure(file, "word/document.xml", ext);
            resolvedMime = DOCX_MIME;
        } else if ("pptx".equals(ext)) {
            verifyOoxmlStructure(file, "ppt/presentation.xml", ext);
            resolvedMime = PPTX_MIME;
        }

        return new ValidatedMedia(originalName, ext, resolvedMime, file.getSize());
    }

    private void verifyOoxmlStructure(MultipartFile file, String requiredPart, String ext) {
        boolean hasContentTypes = false;
        boolean hasRequiredPart = false;
        int entryCount = 0;

        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(file.getInputStream()))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_OOXML_ZIP_ENTRIES) {
                    throw DomainExceptions.badRequest(
                            "INVALID_FILE_CONTENT",
                            "Uploaded ." + ext + " archive exceeds maximum permitted internal entry count."
                    );
                }
                String name = entry.getName();
                if (name == null || name.contains("..") || name.startsWith("/") || name.startsWith("\\")) {
                    throw DomainExceptions.badRequest(
                            "INVALID_FILE_CONTENT",
                            "Uploaded ." + ext + " archive contains unsafe internal paths."
                    );
                }
                if ("[Content_Types].xml".equals(name)) {
                    hasContentTypes = true;
                } else if (requiredPart.equals(name)) {
                    hasRequiredPart = true;
                }
                zis.closeEntry();
            }
        } catch (IOException ex) {
            throw DomainExceptions.badRequest(
                    "INVALID_FILE_CONTENT",
                    "Uploaded ." + ext + " file is not a valid OOXML document."
            );
        }

        if (!hasContentTypes || !hasRequiredPart) {
            throw DomainExceptions.badRequest(
                    "INVALID_FILE_CONTENT",
                    "Uploaded file is not a valid ." + ext + " document."
            );
        }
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
