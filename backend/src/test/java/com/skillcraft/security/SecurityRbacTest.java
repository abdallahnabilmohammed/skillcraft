package com.skillcraft.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillcraft.admin.AdminController;
import com.skillcraft.admin.AdminUserService;
import com.skillcraft.admin.dto.AdminStatsResponse;
import com.skillcraft.auth.EmailChangeService;
import com.skillcraft.auth.UserSessionRepository;
import com.skillcraft.config.SecurityConfig;
import com.skillcraft.user.AccountStatus;
import com.skillcraft.user.InstructorApprovalStatus;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.MeController;
import com.skillcraft.user.UserProfileService;
import com.skillcraft.user.UserRole;
import com.skillcraft.user.dto.MeResponse;
import java.time.Instant;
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

@WebMvcTest({AdminController.class, MeController.class})
@Import({SecurityConfig.class, JwtSessionAuthenticationFilter.class, SecurityRbacTest.TestSecurityBeans.class})
class SecurityRbacTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminUserService adminUserService;

    @MockitoBean
    private UserProfileService userProfileService;

    @MockitoBean
    private EmailChangeService emailChangeService;

    @MockitoBean
    private CookieHelper cookieHelper;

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
    void unauthenticatedAdminRequestReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/admin/stats"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    @Test
    void studentAccessingAdminEndpointReturns403() throws Exception {
        mockMvc.perform(get("/api/v1/admin/stats")
                        .with(authentication(authFor(10L, UserRole.STUDENT, null))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));
    }

    @Test
    void approvedInstructorAccessingAdminEndpointReturns403() throws Exception {
        mockMvc.perform(get("/api/v1/admin/stats")
                        .with(authentication(authFor(20L, UserRole.INSTRUCTOR, InstructorApprovalStatus.APPROVED))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminAccessingAdminStatsReturns200() throws Exception {
        when(adminUserService.getStats()).thenReturn(new AdminStatsResponse(12L, 3L, 5L));

        mockMvc.perform(get("/api/v1/admin/stats")
                        .with(authentication(authFor(1L, UserRole.ADMIN, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalStudents").value(12))
                .andExpect(jsonPath("$.totalInstructors").value(3))
                .andExpect(jsonPath("$.currentlyPublishedCourses").value(5));
    }

    @Test
    void studentCannotReapplyAsInstructor() throws Exception {
        mockMvc.perform(post("/api/v1/me/instructor-application/reapply")
                        .with(authentication(authFor(10L, UserRole.STUDENT, null))))
                .andExpect(status().isForbidden());
    }

    @Test
    void unapprovedInstructorCanReapply() throws Exception {
        MeResponse me = new MeResponse(
                25L, "Prof Sam", "sam@example.com", UserRole.INSTRUCTOR, true, AccountStatus.ACTIVE,
                null, null, null, null, null, "Bio", InstructorApprovalStatus.PENDING_APPROVAL, null, Instant.now()
        );
        when(userProfileService.reapplyAsInstructor(25L)).thenReturn(me);

        mockMvc.perform(post("/api/v1/me/instructor-application/reapply")
                        .with(authentication(authFor(25L, UserRole.INSTRUCTOR, InstructorApprovalStatus.REJECTED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.instructorApprovalStatus").value("PENDING_APPROVAL"));
    }

    @Test
    void emailChangeVerifyEndpointIsPublic() throws Exception {
        mockMvc.perform(post("/api/v1/me/email-change/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"some-valid-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());
    }
}
