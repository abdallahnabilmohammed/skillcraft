package com.skillcraft.learning;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillcraft.auth.UserSessionRepository;
import com.skillcraft.config.SecurityConfig;
import com.skillcraft.media.MediaCategory;
import com.skillcraft.media.MediaController;
import com.skillcraft.media.MediaFile;
import com.skillcraft.media.MediaService;
import com.skillcraft.media.StorageProviderType;
import com.skillcraft.security.JwtProperties;
import com.skillcraft.security.JwtSessionAuthenticationFilter;
import com.skillcraft.security.JwtTokenService;
import com.skillcraft.security.SkillCraftPrincipal;
import com.skillcraft.user.InstructorApprovalStatus;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({ClassroomController.class, MediaController.class})
@Import({SecurityConfig.class, JwtSessionAuthenticationFilter.class, MediaStreamingAndClassroomRbacTest.TestSecurityBeans.class})
class MediaStreamingAndClassroomRbacTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ClassroomLearningService classroomLearningService;
    @MockitoBean
    private MediaService mediaService;
    @MockitoBean
    private JwtTokenService jwtTokenService;
    @MockitoBean
    private UserSessionRepository userSessionRepository;
    @MockitoBean
    private InstructorProfileRepository instructorProfileRepository;

    @TestConfiguration
    static class TestSecurityBeans {
        @Bean
        JwtProperties jwtProperties() {
            return new JwtProperties("skillcraft-test", "dGVzdC1zZWNyZXQtMzItYnl0ZXMtbWluaW11bS1rZXk=", 15, 120, 7, 5, "sc_refresh_token", false);
        }
    }

    private static Authentication authFor(Long userId, UserRole role, InstructorApprovalStatus approvalStatus) {
        SkillCraftPrincipal principal = new SkillCraftPrincipal(
                userId,
                role.name().toLowerCase() + "@skillcraft.local",
                role,
                approvalStatus,
                UUID.randomUUID(),
                0
        );
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    @Test
    void classroomEndpointRequiresStudentRole() throws Exception {
        mockMvc.perform(get("/api/v1/learning/courses/1"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/learning/courses/1")
                        .with(authentication(authFor(20L, UserRole.INSTRUCTOR, InstructorApprovalStatus.APPROVED))))
                .andExpect(status().isForbidden());
    }

    @Test
    void courseVideoSupportsHttpRange206PartialContentAnd416OutOfBounds() throws Exception {
        UUID publicId = UUID.randomUUID();
        byte[] payload = "0123456789".getBytes(StandardCharsets.UTF_8);
        User uploader = new User("inst@example.com", "hash", "Prof", UserRole.INSTRUCTOR, Instant.now());
        MediaFile meta = new MediaFile(
                publicId, StorageProviderType.LOCAL, "course_video/v.mp4", MediaCategory.COURSE_VIDEO,
                "lesson1.mp4", "video/mp4", "mp4", payload.length, "a".repeat(64), uploader, Instant.now()
        );

        when(mediaService.loadAuthorized(eq(publicId), any()))
                .thenReturn(new MediaService.MediaDownload(meta, new ByteArrayResource(payload)));

        mockMvc.perform(get("/api/v1/media/files/" + publicId)
                        .header(HttpHeaders.RANGE, "bytes=0-4")
                        .with(authentication(authFor(10L, UserRole.STUDENT, null))))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 0-4/10"))
                .andExpect(content().bytes("01234".getBytes(StandardCharsets.UTF_8)));

        mockMvc.perform(get("/api/v1/media/files/" + publicId)
                        .header(HttpHeaders.RANGE, "bytes=50-60")
                        .with(authentication(authFor(10L, UserRole.STUDENT, null))))
                .andExpect(status().isRequestedRangeNotSatisfiable())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes */10"));
    }

    @Test
    void learningMaterialReturnsAttachmentContentDisposition() throws Exception {
        UUID publicId = UUID.randomUUID();
        byte[] pdf = "%PDF-1.4".getBytes(StandardCharsets.UTF_8);
        User uploader = new User("inst@example.com", "hash", "Prof", UserRole.INSTRUCTOR, Instant.now());
        MediaFile meta = new MediaFile(
                publicId, StorageProviderType.LOCAL, "learning_material/s.pdf", MediaCategory.LEARNING_MATERIAL,
                "slides.pdf", "application/pdf", "pdf", pdf.length, "b".repeat(64), uploader, Instant.now()
        );

        when(mediaService.loadAuthorized(eq(publicId), any()))
                .thenReturn(new MediaService.MediaDownload(meta, new ByteArrayResource(pdf)));

        mockMvc.perform(get("/api/v1/media/files/" + publicId)
                        .with(authentication(authFor(10L, UserRole.STUDENT, null))))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("slides.pdf")));
    }

    @Test
    void malformedRangeReturns416AndPublishedCoverImageUsesPublicCacheControlPerM56AndM57() throws Exception {
        UUID videoId = UUID.randomUUID();
        byte[] payload = "0123456789".getBytes(StandardCharsets.UTF_8);
        User uploader = new User("inst@example.com", "hash", "Prof", UserRole.INSTRUCTOR, Instant.now());
        MediaFile videoMeta = new MediaFile(
                videoId, StorageProviderType.LOCAL, "course_video/v.mp4", MediaCategory.COURSE_VIDEO,
                "lesson1.mp4", "video/mp4", "mp4", payload.length, "a".repeat(64), uploader, Instant.now()
        );
        when(mediaService.loadAuthorized(eq(videoId), any()))
                .thenReturn(new MediaService.MediaDownload(videoMeta, new ByteArrayResource(payload), false));

        mockMvc.perform(get("/api/v1/media/files/" + videoId)
                        .header(HttpHeaders.RANGE, "bytes=not-a-valid-range")
                        .with(authentication(authFor(10L, UserRole.STUDENT, null))))
                .andExpect(status().isRequestedRangeNotSatisfiable())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes */10"));

        UUID coverId = UUID.randomUUID();
        byte[] img = new byte[]{1, 2, 3, 4};
        MediaFile coverMeta = new MediaFile(
                coverId, StorageProviderType.LOCAL, "course_image/c.png", MediaCategory.COURSE_IMAGE,
                "cover.png", "image/png", "png", img.length, "c".repeat(64), uploader, Instant.now()
        );
        when(mediaService.loadAuthorized(eq(coverId), any()))
                .thenReturn(new MediaService.MediaDownload(coverMeta, new ByteArrayResource(img), true));

        mockMvc.perform(get("/api/v1/media/files/" + coverId))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, org.hamcrest.Matchers.containsString("public")))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, org.hamcrest.Matchers.containsString("max-age=86400")));
    }
}
