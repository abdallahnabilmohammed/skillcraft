package com.skillcraft.media;

import com.skillcraft.course.CourseVersionRepository;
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
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MediaService {

    private static final HexFormat HEX = HexFormat.of();

    private final MediaValidationService validationService;
    private final FileStorageProvider storageProvider;
    private final MediaFileRepository mediaFileRepository;
    private final CourseVersionRepository courseVersionRepository;
    private final CourseMediaAuthorizationService courseMediaAuthService;

    public MediaService(
            MediaValidationService validationService,
            FileStorageProvider storageProvider,
            MediaFileRepository mediaFileRepository,
            CourseVersionRepository courseVersionRepository,
            CourseMediaAuthorizationService courseMediaAuthService
    ) {
        this.validationService = validationService;
        this.storageProvider = storageProvider;
        this.mediaFileRepository = mediaFileRepository;
        this.courseVersionRepository = courseVersionRepository;
        this.courseMediaAuthService = courseMediaAuthService;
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

        // M5.5: Delete stored file if the surrounding DB transaction rolls back (prevents orphaned files on disk)
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != TransactionSynchronization.STATUS_COMMITTED) {
                        storageProvider.deleteQuietly(storageKey);
                    }
                }
            });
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
        try {
            return mediaFileRepository.save(mediaFile);
        } catch (RuntimeException ex) {
            if (!TransactionSynchronizationManager.isActualTransactionActive()) {
                storageProvider.deleteQuietly(storageKey);
            }
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public MediaDownload loadAuthorized(UUID publicId, SkillCraftPrincipal principal) {
        MediaFile mediaFile = mediaFileRepository.findWithUploaderByPublicId(publicId)
                .orElseThrow(() -> DomainExceptions.notFound("MEDIA_NOT_FOUND", "Media file not found."));

        boolean publiclyCacheable = false;

        if (mediaFile.getMediaCategory() == MediaCategory.COURSE_IMAGE) {
            boolean isPublicPublishedCourseImage = courseVersionRepository.isPublicPublishedCourseImage(mediaFile.getId());
            if (isPublicPublishedCourseImage) {
                publiclyCacheable = true;
            } else {
                if (principal == null) {
                    throw DomainExceptions.unauthorized("UNAUTHORIZED", "Authentication is required.");
                }
                boolean isOwner = mediaFile.getUploadedBy().getId().equals(principal.userId());
                boolean isAdmin = principal.role() == UserRole.ADMIN;
                boolean isEnrolledStudent = principal.role() == UserRole.STUDENT
                        && courseMediaAuthService.canStudentAccessCourseImage(principal.userId(), mediaFile.getId());
                if (!isOwner && !isAdmin && !isEnrolledStudent) {
                    throw DomainExceptions.forbidden("MEDIA_ACCESS_DENIED", "You do not have permission to access this file.");
                }
            }
        } else if (mediaFile.getMediaCategory() == MediaCategory.PROFILE_IMAGE) {
            if (principal == null) {
                throw DomainExceptions.unauthorized("UNAUTHORIZED", "Authentication is required.");
            }
            User uploader = mediaFile.getUploadedBy();
            boolean isOwner = uploader.getId().equals(principal.userId());
            boolean isAdmin = principal.role() == UserRole.ADMIN;
            boolean isApprovedInstructorAvatar = courseMediaAuthService.isActiveApprovedInstructorAvatar(mediaFile.getId());
            boolean isEnrolledStudentAvatarForInstructor = principal.role() == UserRole.INSTRUCTOR
                    && courseMediaAuthService.canInstructorAccessStudentAvatar(principal.userId(), mediaFile.getId());
            if (!isOwner && !isAdmin && !isApprovedInstructorAvatar && !isEnrolledStudentAvatarForInstructor) {
                throw DomainExceptions.forbidden("MEDIA_ACCESS_DENIED", "You do not have permission to access this file.");
            }
        } else if (mediaFile.getMediaCategory() == MediaCategory.COURSE_VIDEO) {
            if (principal == null) {
                throw DomainExceptions.unauthorized("UNAUTHORIZED", "Authentication is required.");
            }
            boolean isOwner = mediaFile.getUploadedBy().getId().equals(principal.userId());
            boolean isAdmin = principal.role() == UserRole.ADMIN;
            boolean isEnrolledStudent = principal.role() == UserRole.STUDENT
                    && courseMediaAuthService.canStudentAccessCourseVideo(principal.userId(), mediaFile.getId());
            if (!isOwner && !isAdmin && !isEnrolledStudent) {
                throw DomainExceptions.forbidden("MEDIA_ACCESS_DENIED", "You do not have permission to access this video.");
            }
        } else {
            // LEARNING_MATERIAL
            if (principal == null) {
                throw DomainExceptions.unauthorized("UNAUTHORIZED", "Authentication is required.");
            }
            boolean isOwner = mediaFile.getUploadedBy().getId().equals(principal.userId());
            boolean isAdmin = principal.role() == UserRole.ADMIN;
            boolean isEnrolledStudent = principal.role() == UserRole.STUDENT
                    && courseMediaAuthService.canStudentAccessLearningMaterial(principal.userId(), mediaFile.getId());
            if (!isOwner && !isAdmin && !isEnrolledStudent) {
                throw DomainExceptions.forbidden("MEDIA_ACCESS_DENIED", "You do not have permission to access this learning material.");
            }
        }

        Resource resource = storageProvider.loadAsResource(mediaFile.getStorageKey());
        return new MediaDownload(mediaFile, resource, publiclyCacheable);
    }

    public record MediaDownload(MediaFile mediaFile, Resource resource, boolean publiclyCacheable) {
        public MediaDownload(MediaFile mediaFile, Resource resource) {
            this(mediaFile, resource, false);
        }
    }
}
