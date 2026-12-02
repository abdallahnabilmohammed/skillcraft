package com.skillcraft.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillcraft.config.SecurityConfig;
import com.skillcraft.exception.GlobalExceptionHandler;
import com.skillcraft.security.CookieHelper;
import com.skillcraft.security.JwtProperties;
import com.skillcraft.security.JwtSessionAuthenticationFilter;
import com.skillcraft.security.JwtTokenService;
import com.skillcraft.security.SkillCraftPrincipal;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import java.time.Instant;
import java.util.Optional;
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

@WebMvcTest(AuthController.class)
@Import({
        SecurityConfig.class,
        JwtSessionAuthenticationFilter.class,
        GlobalExceptionHandler.class,
        AuthControllerSecurityBatch2Test.TestSecurityBeans.class
})
class AuthControllerSecurityBatch2Test {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private SessionService sessionService;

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

    @Test
    void logoutSucceedsWithExpiredOrMissingJwtUsingRefreshCookieFallbackPerM2() throws Exception {
        when(cookieHelper.extractRefreshToken(any())).thenReturn(Optional.of("cookie-refresh-token"));

        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());

        verify(sessionService).revokeSessionByRefreshToken(
                eq("cookie-refresh-token"), eq(SessionRevocationReason.LOGOUT), any(Instant.class));
        verify(cookieHelper).clearRefreshTokenCookie(any());
    }

    @Test
    void logoutWithValidJwtRevokesPrincipalSessionAndClearsCookiePerM2() throws Exception {
        UUID sessionId = UUID.randomUUID();
        SkillCraftPrincipal principal = new SkillCraftPrincipal(
                10L, "student@skillcraft.local", UserRole.STUDENT, null, sessionId, 0);
        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

        mockMvc.perform(post("/api/v1/auth/logout").with(authentication(auth)))
                .andExpect(status().isOk());

        verify(sessionService).revokeSession(eq(sessionId), eq(SessionRevocationReason.LOGOUT), any(Instant.class));
        verify(cookieHelper).clearRefreshTokenCookie(any());
    }

    @Test
    void forgotPasswordIgnoresSpoofedXForwardedForAndUsesRemoteAddrPerH3() throws Exception {
        mockMvc.perform(post("/api/v1/auth/password/forgot")
                        .header("X-Forwarded-For", "203.0.113.99, 198.51.100.1")
                        .with(req -> {
                            req.setRemoteAddr("192.0.2.50");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@example.com\"}"))
                .andExpect(status().isOk());

        verify(authService).requestPasswordRecovery(any(), eq("192.0.2.50"));
    }

    @Test
    void verificationTokenTruncatesOversizedClientIpTo45CharsPerH3() {
        Instant now = Instant.now();
        User user = new User("u@example.com", "$hash", "U", UserRole.STUDENT, now);
        String ip100 = "1".repeat(100);
        VerificationToken token = new VerificationToken(
                user, VerificationTokenType.PASSWORD_RESET, "a".repeat(64),
                now, now.plusSeconds(3600), ip100);

        assertThat(token.getRequestedIp()).hasSize(45);
    }
}
