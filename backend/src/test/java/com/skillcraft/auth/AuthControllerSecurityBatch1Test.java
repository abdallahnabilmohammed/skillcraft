package com.skillcraft.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillcraft.config.SecurityConfig;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.exception.GlobalExceptionHandler;
import com.skillcraft.security.CookieHelper;
import com.skillcraft.security.JwtProperties;
import com.skillcraft.security.JwtSessionAuthenticationFilter;
import com.skillcraft.security.JwtTokenService;
import com.skillcraft.security.SkillCraftPrincipal;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.MeController;
import com.skillcraft.user.UserProfileService;
import com.skillcraft.user.UserRole;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({AuthController.class, MeController.class})
@Import({
        SecurityConfig.class,
        JwtSessionAuthenticationFilter.class,
        GlobalExceptionHandler.class,
        AuthControllerSecurityBatch1Test.TestSecurityBeans.class
})
class AuthControllerSecurityBatch1Test {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private SessionService sessionService;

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

    private static Authentication studentAuth(Long userId) {
        SkillCraftPrincipal principal = new SkillCraftPrincipal(
                userId, "student@skillcraft.local", UserRole.STUDENT, null, UUID.randomUUID(), 0);
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    @Test
    void registerRejects73AsciiAnd37ArabicBytesWith400ValidationError() throws Exception {
        String ascii73 = "a".repeat(73);
        String arabic37 = "\u0645".repeat(37);

        mockMvc.perform(post("/api/v1/auth/register/student")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Alice\",\"email\":\"alice@example.com\",\"password\":\"" + ascii73 + "\",\"passwordConfirmation\":\"" + ascii73 + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.password").exists());

        mockMvc.perform(post("/api/v1/auth/register/student")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Ali\",\"email\":\"ali@example.com\",\"password\":\"" + arabic37 + "\",\"passwordConfirmation\":\"" + arabic37 + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.password").value("Password must not exceed 72 UTF-8 bytes."));

        verify(authService, never()).register(any(), any(), any());
    }

    @Test
    void loginRejectsOver128CharsWith400AndDelegates73BytesToServiceFor401() throws Exception {
        String chars129 = "a".repeat(129);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@example.com\",\"password\":\"" + chars129 + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        String chars73 = "a".repeat(73);
        when(authService.login(any(), any(), any()))
                .thenThrow(DomainExceptions.unauthorized("INVALID_CREDENTIALS", "Invalid email or password."));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@example.com\",\"password\":\"" + chars73 + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
    }

    @Test
    void cancelPendingRegistrationReturnsUniform401AndDeactivatedToken403() throws Exception {
        doThrow(DomainExceptions.unauthorized("INVALID_CREDENTIALS", "Invalid email or password."))
                .when(authService).cancelPendingRegistration(any());

        mockMvc.perform(delete("/api/v1/auth/verify-email/pending")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@example.com\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));

        doThrow(DomainExceptions.forbidden("ACCOUNT_DEACTIVATED", "Account is deactivated."))
                .when(authService).cancelPendingRegistration(any());

        mockMvc.perform(delete("/api/v1/auth/verify-email/pending")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"deactivated-user-token\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_DEACTIVATED"));
    }

    @Test
    void changePasswordRateLimitReturns429WithoutClearingRefreshCookieOrRevokingSession() throws Exception {
        doThrow(DomainExceptions.tooManyRequests(
                "PASSWORD_CHANGE_RATE_LIMIT",
                "Too many failed password change attempts. Please try again in 15 minutes."))
                .when(userProfileService).changePassword(eq(10L), any());

        mockMvc.perform(put("/api/v1/me/password")
                        .with(authentication(studentAuth(10L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrongPass\",\"newPassword\":\"NewPass123!\",\"newPasswordConfirmation\":\"NewPass123!\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("PASSWORD_CHANGE_RATE_LIMIT"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        verify(cookieHelper, never()).clearRefreshTokenCookie(any());
        verify(sessionService, never()).revokeSession(any(), any(), any());
        verify(sessionService, never()).revokeAllUserSessions(any(), any(), any());
    }

    @Test
    void successfulChangePasswordClearsRefreshCookie() throws Exception {
        doNothing().when(userProfileService).changePassword(eq(10L), any());

        mockMvc.perform(put("/api/v1/me/password")
                        .with(authentication(studentAuth(10L)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"oldPass123\",\"newPassword\":\"NewPass123!\",\"newPasswordConfirmation\":\"NewPass123!\"}"))
                .andExpect(status().isOk());

        verify(cookieHelper).clearRefreshTokenCookie(any());
    }

    @Test
    void preservesFrAuth14DuplicateRegistration409AndFrAuth09UnverifiedLogin403() throws Exception {
        doThrow(DomainExceptions.conflict(
                "EMAIL_ALREADY_REGISTERED",
                "This email address is already registered. Please log in or use password recovery."))
                .when(authService).register(any(), eq(UserRole.STUDENT), any());

        mockMvc.perform(post("/api/v1/auth/register/student")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Alice\",\"email\":\"alice@example.com\",\"password\":\"password123\",\"passwordConfirmation\":\"password123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("EMAIL_ALREADY_REGISTERED"));

        when(authService.login(any(), any(), any()))
                .thenThrow(DomainExceptions.forbidden("EMAIL_NOT_VERIFIED", "Please verify your email address before logging in."));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"unverified@example.com\",\"password\":\"password123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("EMAIL_NOT_VERIFIED"));
    }
}
