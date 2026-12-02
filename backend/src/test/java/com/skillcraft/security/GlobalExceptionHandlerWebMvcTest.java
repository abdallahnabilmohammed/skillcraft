package com.skillcraft.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillcraft.auth.AuthController;
import com.skillcraft.auth.AuthService;
import com.skillcraft.auth.SessionService;
import com.skillcraft.config.SecurityConfig;
import com.skillcraft.course.CourseDiscoveryController;
import com.skillcraft.course.CourseDiscoveryService;
import com.skillcraft.course.FavoriteCourseService;
import com.skillcraft.exception.GlobalExceptionHandler;
import com.skillcraft.health.HealthController;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.auth.UserSessionRepository;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * End-to-end MockMvc verification for Priority 6 (H1.1 & H1.2):
 * Ensures client errors, unsupported methods/media types, and concurrency/integrity
 * exceptions return RFC 7807 4xx ProblemDetail responses instead of 500.
 */
@WebMvcTest({AuthController.class, CourseDiscoveryController.class, HealthController.class})
@Import({
        SecurityConfig.class,
        JwtSessionAuthenticationFilter.class,
        GlobalExceptionHandler.class,
        GlobalExceptionHandlerWebMvcTest.TestSecurityBeans.class
})
class GlobalExceptionHandlerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private SessionService sessionService;

    @MockitoBean
    private CourseDiscoveryService courseDiscoveryService;

    @MockitoBean
    private FavoriteCourseService favoriteCourseService;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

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
            String secret = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());
            return new JwtProperties("skillcraft-backend", secret, 15, 120, 7, 5, "sc_refresh_token", false);
        }

        @Bean
        CookieHelper cookieHelper(JwtProperties props) {
            return new CookieHelper(props);
        }
    }

    @Test
    void malformedJsonReturns400PerH11() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{broken-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MALFORMED_REQUEST_BODY"));
    }

    @Test
    void validationErrorReturns400WithErrorsMapPerH11() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void invalidPathVariableTypeReturns400PerH11() throws Exception {
        mockMvc.perform(get("/api/v1/courses/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"));
    }

    @Test
    void unsupportedHttpMethodReturns405PerH11() throws Exception {
        mockMvc.perform(delete("/api/v1/health"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.errorCode").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void unsupportedContentTypeReturns415PerH11() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("plain text payload"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.errorCode").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void optimisticLockFailureReturns409PerH12() throws Exception {
        when(authService.login(any(), any(), any()))
                .thenThrow(new OptimisticLockingFailureException("stale entity version"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\",\"password\":\"ValidPass123!\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void dataIntegrityViolationReturns409PerH12() throws Exception {
        when(authService.login(any(), any(), any()))
                .thenThrow(new DataIntegrityViolationException("unique index violation"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\",\"password\":\"ValidPass123!\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DATA_INTEGRITY_CONFLICT"));
    }
}
