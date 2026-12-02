package com.skillcraft.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.auth.UserSession;
import com.skillcraft.auth.UserSessionRepository;
import com.skillcraft.exception.GlobalExceptionHandler;
import com.skillcraft.notification.Notification;
import com.skillcraft.notification.NotificationType;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;

class Priority2ReliabilityAndMediaAuthTest {

    private static final String TEST_SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes());

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void mediaCookieAuthenticatesOnlyGetHeadOnMediaFilesEndpointsPerC3() throws Exception {
        JwtTokenService jwtTokenService = mock(JwtTokenService.class);
        UserSessionRepository sessionRepo = mock(UserSessionRepository.class);
        InstructorProfileRepository instRepo = mock(InstructorProfileRepository.class);
        JwtProperties props = new JwtProperties("skillcraft-backend", TEST_SECRET, 15, 120, 7, 5, "sc_refresh_token", false);
        JwtSessionAuthenticationFilter filter = new JwtSessionAuthenticationFilter(jwtTokenService, sessionRepo, instRepo, props);

        Instant now = Instant.now();
        User user = new User("student@example.com", "$hash", "Student", UserRole.STUDENT, now.minusSeconds(3600));
        user.markEmailVerified(now.minusSeconds(3500));
        ReflectionTestUtils.setField(user, "id", 77L);
        UUID sessionId = UUID.randomUUID();
        UserSession session = new UserSession(
                sessionId, user, UUID.randomUUID(),
                now.minusSeconds(10), now.plusSeconds(3600), now.plusSeconds(86400),
                "JUnit", "127.0.0.1"
        );
        Jwt jwt = new Jwt("media-jwt", now, now.plusSeconds(300), Map.of("alg", "HS256"),
                Map.of("sub", "77", "sid", sessionId.toString(), "tv", 0));
        when(jwtTokenService.decode("media-jwt")).thenReturn(jwt);
        when(sessionRepo.findWithUserById(sessionId)).thenReturn(Optional.of(session));

        // 1. GET /api/v1/media/files/{id} with sc_media_token -> authenticated!
        MockHttpServletRequest mediaGet = new MockHttpServletRequest("GET", "/api/v1/media/files/" + UUID.randomUUID());
        mediaGet.setCookies(new Cookie(CookieHelper.MEDIA_COOKIE_NAME, "media-jwt"));
        filter.doFilter(mediaGet, new MockHttpServletResponse(), mock(FilterChain.class));
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();

        SecurityContextHolder.clearContext();

        // 2. GET /api/v1/me with sc_media_token -> must NOT authenticate!
        MockHttpServletRequest apiGet = new MockHttpServletRequest("GET", "/api/v1/me");
        apiGet.setCookies(new Cookie(CookieHelper.MEDIA_COOKIE_NAME, "media-jwt"));
        filter.doFilter(apiGet, new MockHttpServletResponse(), mock(FilterChain.class));
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        // 3. POST /api/v1/media/files/{id} with sc_media_token -> must NOT authenticate!
        MockHttpServletRequest mediaPost = new MockHttpServletRequest("POST", "/api/v1/media/files/" + UUID.randomUUID());
        mediaPost.setCookies(new Cookie(CookieHelper.MEDIA_COOKIE_NAME, "media-jwt"));
        filter.doFilter(mediaPost, new MockHttpServletResponse(), mock(FilterChain.class));
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void globalExceptionHandlerMapsClientAndConcurrencyErrorsToProper4xxStatusPerH1() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ProblemDetail malformed = handler.handleUnreadableBody(
                new HttpMessageNotReadableException("bad json", new MockHttpInputMessage(new byte[0])));
        assertThat(malformed.getStatus()).isEqualTo(400);
        assertThat(malformed.getProperties()).containsEntry("errorCode", "MALFORMED_REQUEST_BODY");

        ProblemDetail methodNotAllowed = handler.handleMethodNotAllowed(
                new HttpRequestMethodNotSupportedException("DELETE"));
        assertThat(methodNotAllowed.getStatus()).isEqualTo(405);
        assertThat(methodNotAllowed.getProperties()).containsEntry("errorCode", "METHOD_NOT_ALLOWED");

        ProblemDetail unsupportedMedia = handler.handleUnsupportedMediaType(
                new HttpMediaTypeNotSupportedException("text/plain"));
        assertThat(unsupportedMedia.getStatus()).isEqualTo(415);
        assertThat(unsupportedMedia.getProperties()).containsEntry("errorCode", "UNSUPPORTED_MEDIA_TYPE");

        ProblemDetail optLock = handler.handleOptimisticLock(new OptimisticLockingFailureException("version mismatch"));
        assertThat(optLock.getStatus()).isEqualTo(409);
        assertThat(optLock.getProperties()).containsEntry("errorCode", "CONCURRENT_MODIFICATION");

        ProblemDetail dataConflict = handler.handleDataIntegrityViolation(new DataIntegrityViolationException("duplicate key"));
        assertThat(dataConflict.getStatus()).isEqualTo(409);
        assertThat(dataConflict.getProperties()).containsEntry("errorCode", "DATA_INTEGRITY_CONFLICT");

        ProblemDetail illegalArg = handler.handleIllegalArgument(new IllegalArgumentException("internal secret detail"));
        assertThat(illegalArg.getStatus()).isEqualTo(400);
        assertThat(illegalArg.getDetail()).isEqualTo("Invalid request parameter.");
    }

    @Test
    void notificationClampsOversizedTitleAndMessageToSqlServerColumnLimitsPerH5() {
        Instant now = Instant.now();
        User user = new User("inst@example.com", "$hash", "Inst", UserRole.INSTRUCTOR, now);
        String title250 = "T".repeat(250);
        String message1300 = "M".repeat(1300);

        Notification notification = new Notification(
                user, NotificationType.COURSE_REJECTED, title250, message1300, "COURSE_VERSION", 1L, now);

        assertThat(notification.getTitle()).hasSize(200).endsWith("...");
        assertThat(notification.getMessage()).hasSize(1000).endsWith("...");
    }
}
