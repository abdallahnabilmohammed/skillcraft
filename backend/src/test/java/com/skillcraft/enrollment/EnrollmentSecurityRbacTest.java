package com.skillcraft.enrollment;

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
import com.skillcraft.security.JwtProperties;
import com.skillcraft.security.JwtSessionAuthenticationFilter;
import com.skillcraft.security.JwtTokenService;
import com.skillcraft.security.SkillCraftPrincipal;
import com.skillcraft.user.InstructorApprovalStatus;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.UserRole;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({StudentEnrollmentController.class, InstructorEnrollmentController.class})
@Import({SecurityConfig.class, JwtSessionAuthenticationFilter.class, EnrollmentSecurityRbacTest.TestSecurityBeans.class})
class EnrollmentSecurityRbacTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentEnrollmentService studentEnrollmentService;
    @MockitoBean
    private InstructorEnrollmentService instructorEnrollmentService;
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
    void onlyStudentsCanAccessMyAdventuresAndRequestEnrollment() throws Exception {
        mockMvc.perform(get("/api/v1/me/adventures"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/me/adventures")
                        .with(authentication(authFor(20L, UserRole.INSTRUCTOR, InstructorApprovalStatus.APPROVED))))
                .andExpect(status().isForbidden());

        when(studentEnrollmentService.listMyAdventures(eq(10L), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true, true));

        mockMvc.perform(get("/api/v1/me/adventures")
                        .with(authentication(authFor(10L, UserRole.STUDENT, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void onlyApprovedInstructorsCanApproveEnrollmentRequests() throws Exception {
        mockMvc.perform(post("/api/v1/instructor/enrollment-requests/500/approve")
                        .with(authentication(authFor(10L, UserRole.STUDENT, null))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/instructor/enrollment-requests/500/approve")
                        .with(authentication(authFor(21L, UserRole.INSTRUCTOR, InstructorApprovalStatus.PENDING_APPROVAL))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/instructor/enrollment-requests/500/approve")
                        .with(authentication(authFor(20L, UserRole.INSTRUCTOR, InstructorApprovalStatus.APPROVED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());
    }
}
