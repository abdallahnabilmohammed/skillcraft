package com.skillcraft.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.security.JwtProperties;
import com.skillcraft.security.JwtTokenService;
import com.skillcraft.security.TokenHashUtil;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    @Mock
    private UserSessionRepository userSessionRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private InstructorProfileRepository instructorProfileRepository;

    @Mock
    private JwtTokenService jwtTokenService;

    private SessionService sessionService;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties(
                "skillcraft-test",
                "dGVzdC1zZWNyZXQtMzItYnl0ZXMtbWluaW11bS1rZXk=",
                15,
                120,
                7,
                5,
                "sc_refresh_token",
                false
        );
        sessionService = new SessionService(
                userSessionRepository,
                refreshTokenRepository,
                instructorProfileRepository,
                jwtTokenService,
                properties
        );
    }

    @Test
    void rotateRefreshTokenMarksOldUsedAndIssuesNewTokensPerD9() {
        Instant now = Instant.now();
        User user = new User("student@example.com", "$hash", "Student", UserRole.STUDENT, now.minusSeconds(600));
        user.markEmailVerified(now.minusSeconds(500));
        ReflectionTestUtils.setField(user, "id", 1L);

        UUID sessionId = UUID.randomUUID();
        UserSession session = new UserSession(
                sessionId,
                user,
                UUID.randomUUID(),
                now.minusSeconds(300),
                now.plusSeconds(3600),
                now.plusSeconds(86400),
                "JUnit",
                "127.0.0.1"
        );

        String rawToken = "initial-opaque-refresh-token";
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);
        RefreshToken existing = new RefreshToken(session, tokenHash, now.minusSeconds(300), session.getAbsoluteExpiresAt());
        ReflectionTestUtils.setField(existing, "id", 100L);

        when(refreshTokenRepository.findWithSessionAndUserByTokenHash(tokenHash)).thenReturn(Optional.of(existing));
        when(refreshTokenRepository.markUsedAtomically(eq(100L), any(LocalDateTime.class))).thenReturn(1);
        when(jwtTokenService.createAccessToken(user, sessionId, now)).thenReturn("new-jwt-access");
        when(jwtTokenService.getAccessTokenExpiresInSeconds()).thenReturn(900L);

        SessionService.IssuedSession rotated = sessionService.rotateRefreshToken(rawToken, now);

        assertThat(rotated.accessToken()).isEqualTo("new-jwt-access");
        assertThat(rotated.rawRefreshToken()).isNotBlank().isNotEqualTo(rawToken);
        verify(refreshTokenRepository).markUsedAtomically(eq(100L), any(LocalDateTime.class));
        verify(userSessionRepository).save(session);
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    void concurrentRefreshRaceDetectedAtomicallyRevokesEntireSessionFamilyPerH6() {
        Instant now = Instant.now();
        User user = new User("student@example.com", "$hash", "Student", UserRole.STUDENT, now.minusSeconds(600));
        user.markEmailVerified(now.minusSeconds(500));
        ReflectionTestUtils.setField(user, "id", 1L);

        UUID sessionId = UUID.randomUUID();
        UserSession session = new UserSession(
                sessionId, user, UUID.randomUUID(),
                now.minusSeconds(300), now.plusSeconds(3600), now.plusSeconds(86400),
                "JUnit", "127.0.0.1"
        );

        String rawToken = "racing-opaque-refresh-token";
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);
        RefreshToken existing = new RefreshToken(session, tokenHash, now.minusSeconds(300), session.getAbsoluteExpiresAt());
        ReflectionTestUtils.setField(existing, "id", 101L);

        when(refreshTokenRepository.findWithSessionAndUserByTokenHash(tokenHash)).thenReturn(Optional.of(existing));
        when(refreshTokenRepository.markUsedAtomically(eq(101L), any(LocalDateTime.class))).thenReturn(0);
        when(refreshTokenRepository.isMarkedUsedInDb(101L)).thenReturn(true);

        assertThatThrownBy(() -> sessionService.rotateRefreshToken(rawToken, now))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(sce.getErrorCode()).isEqualTo("TOKEN_REPLAY_DETECTED");
                });

        assertThat(session.getRevokedAt()).isEqualTo(now);
        assertThat(session.getRevocationReason()).isEqualTo(SessionRevocationReason.TOKEN_REPLAY_DETECTED);
        verify(userSessionRepository).save(session);
        verify(refreshTokenRepository).revokeAllBySessionId(eq(sessionId), eq(now));
    }

    @Test
    void revokeSessionByRefreshTokenRevokesParentSessionPerM2() {
        Instant now = Instant.now();
        User user = new User("student@example.com", "$hash", "Student", UserRole.STUDENT, now.minusSeconds(600));
        ReflectionTestUtils.setField(user, "id", 2L);
        UUID sessionId = UUID.randomUUID();
        UserSession session = new UserSession(
                sessionId, user, UUID.randomUUID(),
                now.minusSeconds(300), now.plusSeconds(3600), now.plusSeconds(86400),
                "JUnit", "127.0.0.1"
        );
        String rawToken = "logout-cookie-refresh-token";
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);
        RefreshToken token = new RefreshToken(session, tokenHash, now.minusSeconds(300), session.getAbsoluteExpiresAt());

        when(refreshTokenRepository.findWithSessionAndUserByTokenHash(tokenHash)).thenReturn(Optional.of(token));

        sessionService.revokeSessionByRefreshToken(rawToken, SessionRevocationReason.LOGOUT, now);

        assertThat(session.getRevokedAt()).isEqualTo(now);
        assertThat(session.getRevocationReason()).isEqualTo(SessionRevocationReason.LOGOUT);
        verify(userSessionRepository).save(session);
        verify(refreshTokenRepository).revokeAllBySessionId(eq(sessionId), eq(now));
    }

    @Test
    void replayOfUsedRefreshTokenRevokesEntireSessionFamilyPerD9() {
        Instant now = Instant.now();
        User user = new User("student@example.com", "$hash", "Student", UserRole.STUDENT, now.minusSeconds(600));
        user.markEmailVerified(now.minusSeconds(500));
        ReflectionTestUtils.setField(user, "id", 1L);

        UUID sessionId = UUID.randomUUID();
        UserSession session = new UserSession(
                sessionId,
                user,
                UUID.randomUUID(),
                now.minusSeconds(300),
                now.plusSeconds(3600),
                now.plusSeconds(86400),
                "JUnit",
                "127.0.0.1"
        );

        String rawToken = "already-rotated-token";
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);
        RefreshToken replayed = new RefreshToken(session, tokenHash, now.minusSeconds(300), session.getAbsoluteExpiresAt());
        replayed.markUsed(now.minusSeconds(60));

        when(refreshTokenRepository.findWithSessionAndUserByTokenHash(tokenHash)).thenReturn(Optional.of(replayed));

        assertThatThrownBy(() -> sessionService.rotateRefreshToken(rawToken, now))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(sce.getErrorCode()).isEqualTo("TOKEN_REPLAY_DETECTED");
                });

        assertThat(session.getRevokedAt()).isEqualTo(now);
        assertThat(session.getRevocationReason()).isEqualTo(SessionRevocationReason.TOKEN_REPLAY_DETECTED);
        verify(userSessionRepository).save(session);
        verify(refreshTokenRepository).revokeAllBySessionId(eq(sessionId), eq(now));
    }
}
