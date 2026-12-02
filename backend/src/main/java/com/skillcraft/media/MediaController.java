package com.skillcraft.media;

import com.skillcraft.security.SkillCraftPrincipal;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/media")
public class MediaController {

    private static final long MAX_VIDEO_RANGE_CHUNK_BYTES = 2L * 1024L * 1024L; // 2 MB streaming chunk
    private static final CacheControl PUBLIC_IMAGE_CACHE = CacheControl.maxAge(Duration.ofDays(1)).cachePublic();
    private static final CacheControl PRIVATE_NO_STORE_CACHE = CacheControl.noStore().cachePrivate();

    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @GetMapping("/files/{publicId}")
    public ResponseEntity<Resource> getFile(
            @PathVariable UUID publicId,
            @RequestParam(defaultValue = "false") boolean download,
            @RequestHeader HttpHeaders headers,
            @AuthenticationPrincipal SkillCraftPrincipal principal
    ) throws IOException {
        MediaService.MediaDownload fileDownload = mediaService.loadAuthorized(publicId, principal);
        MediaFile meta = fileDownload.mediaFile();
        Resource resource = fileDownload.resource();
        MediaType contentType = MediaType.parseMediaType(meta.getMimeType());
        long totalLength = resolveContentLength(resource, meta);

        // HTTP Range streaming (206 Partial Content) for uploaded COURSE_VIDEO (NFR-COMP-02..03 & M5.6)
        if (!download && meta.getMediaCategory() == MediaCategory.COURSE_VIDEO) {
            List<HttpRange> ranges;
            try {
                ranges = headers.getRange();
            } catch (IllegalArgumentException ex) {
                return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                        .header(HttpHeaders.CONTENT_RANGE, "bytes */" + totalLength)
                        .build();
            }

            if (!ranges.isEmpty()) {
                HttpRange range = ranges.get(0);
                long start = range.getRangeStart(totalLength);
                if (start >= totalLength) {
                    return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                            .header(HttpHeaders.CONTENT_RANGE, "bytes */" + totalLength)
                            .build();
                }
                long requestedEnd = range.getRangeEnd(totalLength);
                long rangeLength = Math.min(MAX_VIDEO_RANGE_CHUNK_BYTES, requestedEnd - start + 1);
                long effectiveEnd = start + rangeLength - 1;

                // M5.6: Guarantee stream closure if skipNBytes fails (zero file-descriptor leak)
                InputStream rawStream = resource.getInputStream();
                try {
                    rawStream.skipNBytes(start);
                } catch (Throwable ex) {
                    try {
                        rawStream.close();
                    } catch (IOException suppressed) {
                        ex.addSuppressed(suppressed);
                    }
                    throw ex;
                }
                Resource boundedResource = new InputStreamResource(new BoundedInputStream(rawStream, rangeLength));

                return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                        .contentType(contentType)
                        .contentLength(rangeLength)
                        .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                        .header(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + effectiveEnd + "/" + totalLength)
                        .cacheControl(PRIVATE_NO_STORE_CACHE)
                        .body(boundedResource);
            }
        }

        // M5.7: Allow public browser caching ONLY for immutable published public course covers
        CacheControl cacheControl = fileDownload.publiclyCacheable() ? PUBLIC_IMAGE_CACHE : PRIVATE_NO_STORE_CACHE;

        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(contentType)
                .contentLength(totalLength)
                .cacheControl(cacheControl);

        if (meta.getMediaCategory() == MediaCategory.COURSE_VIDEO) {
            builder.header(HttpHeaders.ACCEPT_RANGES, "bytes");
        }
        if (download || meta.getMediaCategory() == MediaCategory.LEARNING_MATERIAL) {
            builder.header(
                    HttpHeaders.CONTENT_DISPOSITION,
                    ContentDisposition.attachment()
                            .filename(meta.getOriginalFilename(), StandardCharsets.UTF_8)
                            .build()
                            .toString()
            );
        }

        return builder.body(resource);
    }

    private static long resolveContentLength(Resource resource, MediaFile meta) {
        try {
            long actual = resource.contentLength();
            if (actual > 0) {
                return actual;
            }
        } catch (IOException ignored) {
            // Fall back to DB metadata size
        }
        return meta.getSizeBytes();
    }

    private static final class BoundedInputStream extends InputStream {

        private final InputStream delegate;
        private long remaining;

        BoundedInputStream(InputStream delegate, long limit) {
            this.delegate = delegate;
            this.remaining = limit;
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int b = delegate.read();
            if (b >= 0) {
                remaining--;
            }
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int maxToRead = (int) Math.min(len, remaining);
            int read = delegate.read(b, off, maxToRead);
            if (read > 0) {
                remaining -= read;
            }
            return read;
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }
    }
}
