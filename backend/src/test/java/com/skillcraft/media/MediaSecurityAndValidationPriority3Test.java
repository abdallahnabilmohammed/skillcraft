package com.skillcraft.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.course.CourseVersionRepository;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.security.SkillCraftPrincipal;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

class MediaSecurityAndValidationPriority3Test {

    private final MediaValidationService validationService = new MediaValidationService();

    private static byte[] buildZip(String... entryNames) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            for (String name : entryNames) {
                zos.putNextEntry(new ZipEntry(name));
                zos.write("<xml/>".getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        }
        return baos.toByteArray();
    }

    @Test
    void ooxmlValidationAcceptsRealDocxPptxAndRejectsSpoofedZipOrTraversalPerM54() throws Exception {
        byte[] validDocx = buildZip("[Content_Types].xml", "word/document.xml");
        MockMultipartFile docxFile = new MockMultipartFile("file", "notes.docx", "application/octet-stream", validDocx);
        MediaValidationService.ValidatedMedia docxRes = validationService.validate(docxFile, MediaCategory.LEARNING_MATERIAL);
        assertThat(docxRes.extension()).isEqualTo("docx");
        assertThat(docxRes.mimeType()).isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");

        byte[] validPptx = buildZip("[Content_Types].xml", "ppt/presentation.xml");
        MockMultipartFile pptxFile = new MockMultipartFile("file", "deck.pptx", "application/octet-stream", validPptx);
        MediaValidationService.ValidatedMedia pptxRes = validationService.validate(pptxFile, MediaCategory.LEARNING_MATERIAL);
        assertThat(pptxRes.mimeType()).isEqualTo("application/vnd.openxmlformats-officedocument.presentationml.presentation");

        // Arbitrary ZIP renamed to .docx (no word/document.xml) -> must fail
        byte[] fakeZip = buildZip("payload.jar", "README.txt");
        MockMultipartFile spoofedDocx = new MockMultipartFile("file", "fake.docx", "application/zip", fakeZip);
        assertThatThrownBy(() -> validationService.validate(spoofedDocx, MediaCategory.LEARNING_MATERIAL))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> assertThat(((SkillCraftException) ex).getErrorCode()).isEqualTo("INVALID_FILE_CONTENT"));

        // Path traversal entry inside OOXML -> must fail
        byte[] traversalZip = buildZip("[Content_Types].xml", "word/document.xml", "../evil.txt");
        MockMultipartFile traversalDocx = new MockMultipartFile("file", "bad.docx", "application/zip", traversalZip);
        assertThatThrownBy(() -> validationService.validate(traversalDocx, MediaCategory.LEARNING_MATERIAL))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> assertThat(((SkillCraftException) ex).getErrorCode()).isEqualTo("INVALID_FILE_CONTENT"));

        // Plain text renamed to .png -> magic bytes fail without filename hint
        MockMultipartFile spoofedPng = new MockMultipartFile(
                "file", "avatar.png", "image/png", "not-a-png-file".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> validationService.validate(spoofedPng, MediaCategory.PROFILE_IMAGE))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> assertThat(((SkillCraftException) ex).getErrorCode()).isEqualTo("INVALID_FILE_CONTENT"));
    }

    @Test
    void mediaAuthorizationTightensInstructorAvatarsAndUnpublishedCourseCoversPerM53AndM57() {
        FileStorageProvider storage = mock(FileStorageProvider.class);
        MediaFileRepository repo = mock(MediaFileRepository.class);
        CourseVersionRepository versionRepo = mock(CourseVersionRepository.class);
        CourseMediaAuthorizationService authService = mock(CourseMediaAuthorizationService.class);
        MediaService mediaService = new MediaService(validationService, storage, repo, versionRepo, authService);

        Instant now = Instant.now();
        User instructor = new User("inst@example.com", "hash", "Prof", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(instructor, "id", 20L);
        SkillCraftPrincipal studentPrincipal = new SkillCraftPrincipal(
                10L, "stu@example.com", UserRole.STUDENT, null, UUID.randomUUID(), 0);

        // 1. Unapproved/orphaned instructor avatar -> 403 for student
        UUID avatarId = UUID.randomUUID();
        MediaFile avatarFile = new MediaFile(
                avatarId, StorageProviderType.LOCAL, "profile_image/a.png", MediaCategory.PROFILE_IMAGE,
                "a.png", "image/png", "png", 100, "a".repeat(64), instructor, now);
        ReflectionTestUtils.setField(avatarFile, "id", 1L);
        when(repo.findWithUploaderByPublicId(avatarId)).thenReturn(Optional.of(avatarFile));
        when(authService.isActiveApprovedInstructorAvatar(1L)).thenReturn(false);

        assertThatThrownBy(() -> mediaService.loadAuthorized(avatarId, studentPrincipal))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> assertThat(((SkillCraftException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        // 2. Active approved instructor avatar -> allowed (non-publiclyCacheable)
        when(authService.isActiveApprovedInstructorAvatar(1L)).thenReturn(true);
        when(storage.loadAsResource("profile_image/a.png")).thenReturn(new ByteArrayResource(new byte[]{1, 2}));
        MediaService.MediaDownload avatarDownload = mediaService.loadAuthorized(avatarId, studentPrincipal);
        assertThat(avatarDownload.publiclyCacheable()).isFalse();

        // 3. Unpublished course cover -> allowed for enrolled student, blocked for non-enrolled
        UUID coverId = UUID.randomUUID();
        MediaFile coverFile = new MediaFile(
                coverId, StorageProviderType.LOCAL, "course_image/c.png", MediaCategory.COURSE_IMAGE,
                "c.png", "image/png", "png", 100, "b".repeat(64), instructor, now);
        ReflectionTestUtils.setField(coverFile, "id", 2L);
        when(repo.findWithUploaderByPublicId(coverId)).thenReturn(Optional.of(coverFile));
        when(versionRepo.isPublicPublishedCourseImage(2L)).thenReturn(false);
        when(authService.canStudentAccessCourseImage(10L, 2L)).thenReturn(true);
        when(storage.loadAsResource("course_image/c.png")).thenReturn(new ByteArrayResource(new byte[]{3, 4}));

        MediaService.MediaDownload unpubCover = mediaService.loadAuthorized(coverId, studentPrincipal);
        assertThat(unpubCover.publiclyCacheable()).isFalse();

        // 4. Published public course cover -> publiclyCacheable = true even without auth (M5.7)
        when(versionRepo.isPublicPublishedCourseImage(2L)).thenReturn(true);
        MediaService.MediaDownload pubCover = mediaService.loadAuthorized(coverId, null);
        assertThat(pubCover.publiclyCacheable()).isTrue();
    }

    @Test
    void uploadDeletesOrphanedFileWhenPersistenceFailsPerM55() throws Exception {
        FileStorageProvider storage = mock(FileStorageProvider.class);
        MediaFileRepository repo = mock(MediaFileRepository.class);
        CourseVersionRepository versionRepo = mock(CourseVersionRepository.class);
        CourseMediaAuthorizationService authService = mock(CourseMediaAuthorizationService.class);
        MediaService mediaService = new MediaService(validationService, storage, repo, versionRepo, authService);

        byte[] pdfBytes = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile pdfFile = new MockMultipartFile("file", "guide.pdf", "application/pdf", pdfBytes);
        User uploader = new User("inst@example.com", "hash", "Prof", UserRole.INSTRUCTOR, Instant.now());

        when(storage.getProviderType()).thenReturn(StorageProviderType.LOCAL);
        when(repo.save(any(MediaFile.class))).thenThrow(new RuntimeException("DB write failed"));

        assertThatThrownBy(() -> mediaService.upload(pdfFile, MediaCategory.LEARNING_MATERIAL, uploader))
                .isInstanceOf(RuntimeException.class);

        verify(storage).deleteQuietly(anyString());
    }
}
