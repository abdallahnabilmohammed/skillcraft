package com.skillcraft.media;

import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.security.SkillCraftPrincipal;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MediaService {

    private static final HexFormat HEX = HexFormat.of();

    private final MediaValidationService validationService;
    private final FileStorageProvider storageProvider;
    private final MediaFileRepository mediaFileRepository;

    public MediaService(
            MediaValidationService validationService,
            FileStorageProvider storageProvider,
            MediaFileRepository mediaFileRepository
    ) {
        this.validationService = validationService;
        this.storageProvider = storageProvider;
        this.mediaFileRepository = mediaFileRepository;
    }

    @Transactional
    public MediaFile upload(MultipartFile file, MediaCategory category, User uploader) {
        MediaValidationService.ValidatedMedia validated = validationService.validate(file, category);

        UUID publicId = UUID.randomUUID();
        String storageKey = category.name().toLowerCase(Locale.ROOT)
                + "/" + publicId + "." + validated.extension();

        String checksum;
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            try (InputStream raw = file.getInputStream();
                 DigestInputStream dis = new DigestInputStream(raw, sha256)) {
                storageProvider.store(storageKey, dis);
            }
            checksum = HEX.formatHex(sha256.digest());
        } catch (NoSuchAlgorithmException | IOException ex) {
            storageProvider.deleteQuietly(storageKey);
            throw new IllegalStateException("Failed to store uploaded file.", ex);
        }

        MediaFile mediaFile = new MediaFile(
                publicId,
                storageProvider.getProviderType(),
                storageKey,
                category,
                validated.originalFilename(),
                validated.mimeType(),
                validated.extension(),
                validated.sizeBytes(),
                checksum,
                uploader,
                Instant.now()
        );
        return mediaFileRepository.save(mediaFile);
    }

    @Transactional(readOnly = true)
    public MediaDownload loadAuthorized(UUID publicId, SkillCraftPrincipal principal) {
        MediaFile mediaFile = mediaFileRepository.findWithUploaderByPublicId(publicId)
                .orElseThrow(() -> DomainExceptions.notFound("MEDIA_NOT_FOUND", "Media file not found."));

        // Phase 5 authorization for PROFILE_IMAGE (FR-PROFILE-02: student profiles are private in v1)
        if (mediaFile.getMediaCategory() == MediaCategory.PROFILE_IMAGE) {
            User uploader = mediaFile.getUploadedBy();
            boolean isOwner = uploader.getId().equals(principal.userId());
            boolean isAdmin = principal.role() == UserRole.ADMIN;
            boolean isInstructorAvatar = uploader.getRole() == UserRole.INSTRUCTOR;
            if (!isOwner && !isAdmin && !isInstructorAvatar) {
                throw DomainExceptions.forbidden("MEDIA_ACCESS_DENIED", "You do not have permission to access this file.");
            }
        } else {
            // Course media authorization will be expanded in Phases 6 & 8; restrict to owner/admin for now
            boolean isOwner = mediaFile.getUploadedBy().getId().equals(principal.userId());
            boolean isAdmin = principal.role() == UserRole.ADMIN;
            if (!isOwner && !isAdmin) {
                throw DomainExceptions.forbidden("MEDIA_ACCESS_DENIED", "You do not have permission to access this file.");
            }
        }

        Resource resource = storageProvider.loadAsResource(mediaFile.getStorageKey());
        return new MediaDownload(mediaFile, resource);
    }

    public record MediaDownload(MediaFile mediaFile, Resource resource) {
    }
}
