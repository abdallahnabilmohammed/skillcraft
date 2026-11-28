package com.skillcraft.media;

import com.skillcraft.security.SkillCraftPrincipal;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/media")
public class MediaController {

    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @GetMapping("/files/{publicId}")
    public ResponseEntity<Resource> getFile(
            @PathVariable UUID publicId,
            @AuthenticationPrincipal SkillCraftPrincipal principal
    ) {
        MediaService.MediaDownload download = mediaService.loadAuthorized(publicId, principal);
        MediaFile meta = download.mediaFile();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(meta.getMimeType()))
                .contentLength(meta.getSizeBytes())
                .cacheControl(CacheControl.noStore())
                .body(download.resource());
    }
}
