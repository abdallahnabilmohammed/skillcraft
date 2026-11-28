package com.skillcraft.security;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillcraft.auth.UserSessionRepository;
import com.skillcraft.config.SecurityConfig;
import com.skillcraft.exam.FinalBossController;
import com.skillcraft.exam.FinalBossExamService;
import com.skillcraft.gradebook.InstructorGradebookController;
import com.skillcraft.gradebook.InstructorGradebookService;
import com.skillcraft.notification.NotificationController;
import com.skillcraft.notification.NotificationInboxService;
import com.skillcraft.notification.dto.UnreadCountResponse;
import com.skillcraft.rating.CourseRatingController;
import com.skillcraft.rating.CourseRatingService;
import com.skillcraft.user.InstructorApprovalStatus;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.UserRole;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({
        FinalBossController.class,
        InstructorGradebookController.class,
        NotificationController.class,
        CourseRatingController.class
})
@Import({SecurityConfig.class, JwtSessionAuthenticationFilter.class, FinalBossAndGradebookRbacTest.TestSecurityBeans.class})
class FinalBossAndGradebookRbacTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FinalBossExamService finalBossExamService;
    @MockitoBean
    private InstructorGradebookService gradebookService;
    @MockitoBean
    private NotificationInboxService inboxService;
    @MockitoBean
    private CourseRatingService courseRatingService;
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
    void finalBossAndCourseRatingRequireStudentRole() throws Exception {
        mockMvc.perform(post("/api/v1/learning/courses/10/final-boss/start")
                        .with(authentication(authFor(20L, UserRole.INSTRUCTOR, InstructorApprovalStatus.APPROVED))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/me/courses/10/rating")
                        .with(authentication(authFor(1L, UserRole.ADMIN, null)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":10}"))
                .andExpect(status().isForbidden());

        // Rating outside 1..10 returns 400 validation error for students
        mockMvc.perform(post("/api/v1/me/courses/10/rating")
                        .with(authentication(authFor(10L, UserRole.STUDENT, null)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":11}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void gradebookRequiresApprovedInstructorRole() throws Exception {
        mockMvc.perform(put("/api/v1/instructor/attempts/100/grade")
                        .with(authentication(authFor(10L, UserRole.STUDENT, null)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newCorrectCount\":4}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/instructor/attempts/100/grade")
                        .with(authentication(authFor(21L, UserRole.INSTRUCTOR, InstructorApprovalStatus.PENDING_APPROVAL)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newCorrectCount\":4}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void notificationsUnreadCountAccessibleToAuthenticatedUsers() throws Exception {
        when(inboxService.getUnreadCount(10L)).thenReturn(new UnreadCountResponse(3L));

        mockMvc.perform(get("/api/v1/me/notifications/unread-count"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/me/notifications/unread-count")
                        .with(authentication(authFor(10L, UserRole.STUDENT, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(3));
    }
}
