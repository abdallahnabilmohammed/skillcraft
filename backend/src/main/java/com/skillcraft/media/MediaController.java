package com.skillcraft.media;

import com.skillcraft.security.SkillCraftPrincipal;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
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

        // HTTP Range streaming (206 Partial Content) for uploaded COURSE_VIDEO (NFR-COMP-02..03)
        if (!download && meta.getMediaCategory() == MediaCategory.COURSE_VIDEO) {
            List<HttpRange> ranges = headers.getRange();
            if (!ranges.isEmpty()) {
                long totalLength = meta.getSizeBytes();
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

                InputStream rawStream = resource.getInputStream();
                rawStream.skipNBytes(start);
                Resource boundedResource = new InputStreamResource(new BoundedInputStream(rawStream, rangeLength));

                return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                        .contentType(contentType)
                        .contentLength(rangeLength)
                        .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                        .header(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + effectiveEnd + "/" + totalLength)
                        .cacheControl(CacheControl.noStore())
                        .body(boundedResource);
            }
        }

        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(contentType)
                .contentLength(meta.getSizeBytes())
                .cacheControl(CacheControl.noStore());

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
