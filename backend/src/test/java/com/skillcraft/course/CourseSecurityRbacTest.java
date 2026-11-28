package com.skillcraft.course;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillcraft.auth.UserSessionRepository;
import com.skillcraft.common.PageResponse;
import com.skillcraft.config.SecurityConfig;
import com.skillcraft.course.dto.CategoryResponse;
import com.skillcraft.course.dto.CourseVersionDetailResponse;
import com.skillcraft.security.JwtProperties;
import com.skillcraft.security.JwtSessionAuthenticationFilter;
import com.skillcraft.security.JwtTokenService;
import com.skillcraft.security.SkillCraftPrincipal;
import com.skillcraft.user.InstructorApprovalStatus;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.UserRole;
import java.time.Instant;
import java.util.List;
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
        CourseDiscoveryController.class,
        InstructorCourseController.class,
        AdminCourseController.class,
        FavoriteCourseController.class
})
@Import({SecurityConfig.class, JwtSessionAuthenticationFilter.class, CourseSecurityRbacTest.TestSecurityBeans.class})
class CourseSecurityRbacTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CourseDiscoveryService discoveryService;
    @MockitoBean
    private InstructorCourseService instructorCourseService;
    @MockitoBean
    private AdminCourseApprovalService approvalService;
    @MockitoBean
    private FavoriteCourseService favoriteCourseService;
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
    void publicCategoriesAndCoursesAreAccessibleWithoutAuth() throws Exception {
        when(discoveryService.listActiveCategories()).thenReturn(List.of(
                new CategoryResponse(1, "programming-fundamentals", "Programming Fundamentals", "Core prog", (short) 1)
        ));
        when(discoveryService.searchPublishedCourses(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true, true));

        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slug").value("programming-fundamentals"));

        mockMvc.perform(get("/api/v1/courses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void unapprovedInstructorAndStudentCannotCreateCourse() throws Exception {
        String body = """
                {
                  "name": "Java 21",
                  "description": "Complete Java course",
                  "categoryId": 1,
                  "targetAudience": "CS Students",
                  "difficultyLevel": 2
                }
                """;

        mockMvc.perform(post("/api/v1/instructor/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/instructor/courses")
                        .with(authentication(authFor(10L, UserRole.STUDENT, null)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/instructor/courses")
                        .with(authentication(authFor(20L, UserRole.INSTRUCTOR, InstructorApprovalStatus.PENDING_APPROVAL)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void approvedInstructorCanCreateDraftCourse() throws Exception {
        String body = """
                {
                  "name": "Java 21",
                  "description": "Complete Java course",
                  "categoryId": 1,
                  "targetAudience": "CS Students",
                  "difficultyLevel": 2
                }
                """;
        CourseVersionDetailResponse resp = new CourseVersionDetailResponse(
                100L, 200L, 1, CoursePublicationStatus.DRAFT_ONLY, CourseVersionApprovalStatus.DRAFT,
                false, "Java 21", "Complete Java course",
                new CategoryResponse(1, "programming-fundamentals", "Programming Fundamentals", "Core", (short) 1),
                "CS Students", 2, null, null, 0, 21L, "Dr. Ada",
                null, null, null, Instant.now(), Instant.now(), List.of(), List.of(), null, List.of()
        );
        when(instructorCourseService.createDraftCourse(eq(21L), any())).thenReturn(resp);

        mockMvc.perform(post("/api/v1/instructor/courses")
                        .with(authentication(authFor(21L, UserRole.INSTRUCTOR, InstructorApprovalStatus.APPROVED)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.courseId").value(100))
                .andExpect(jsonPath("$.approvalStatus").value("DRAFT"));
    }

    @Test
    void onlyAdminCanApproveCourseSubmissions() throws Exception {
        mockMvc.perform(post("/api/v1/admin/course-submissions/200/approve")
                        .with(authentication(authFor(21L, UserRole.INSTRUCTOR, InstructorApprovalStatus.APPROVED))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/admin/course-submissions/200/approve")
                        .with(authentication(authFor(1L, UserRole.ADMIN, null))))
                .andExpect(status().isOk());
    }

    @Test
    void onlyStudentCanManageFavorites() throws Exception {
        mockMvc.perform(post("/api/v1/me/favorites/100")
                        .with(authentication(authFor(21L, UserRole.INSTRUCTOR, InstructorApprovalStatus.APPROVED))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/me/favorites/100")
                        .with(authentication(authFor(10L, UserRole.STUDENT, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());
    }
}
