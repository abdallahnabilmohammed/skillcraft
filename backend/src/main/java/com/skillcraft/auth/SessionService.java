package com.skillcraft.auth;

import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.security.JwtProperties;
import com.skillcraft.security.JwtTokenService;
import com.skillcraft.security.TokenHashUtil;
import com.skillcraft.user.AccountStatus;
import com.skillcraft.user.InstructorApprovalStatus;
import com.skillcraft.user.InstructorProfile;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionService {

    private final UserSessionRepository userSessionRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final InstructorProfileRepository instructorProfileRepository;
    private final JwtTokenService jwtTokenService;
    private final JwtProperties jwtProperties;

    public SessionService(
            UserSessionRepository userSessionRepository,
            RefreshTokenRepository refreshTokenRepository,
            InstructorProfileRepository instructorProfileRepository,
            JwtTokenService jwtTokenService,
            JwtProperties jwtProperties
    ) {
        this.userSessionRepository = userSessionRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.instructorProfileRepository = instructorProfileRepository;
        this.jwtTokenService = jwtTokenService;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public IssuedSession createSession(User user, String userAgent, String ipAddress, Instant now) {
        UUID sessionId = UUID.randomUUID();
        UUID tokenFamilyId = UUID.randomUUID();
        Instant idleExpiresAt = now.plusSeconds(jwtProperties.sessionIdleTimeoutMinutes() * 60L);
        Instant absoluteExpiresAt = now.plusSeconds(jwtProperties.sessionAbsoluteTimeoutDays() * 86400L);

        UserSession session = new UserSession(
                sessionId,
                user,
                tokenFamilyId,
                now,
                idleExpiresAt,
                absoluteExpiresAt,
                userAgent,
                ipAddress
        );
        userSessionRepository.save(session);

        String rawRefreshToken = TokenHashUtil.generateOpaqueToken();
        RefreshToken refreshToken = new RefreshToken(
                session,
                TokenHashUtil.sha256Hex(rawRefreshToken),
                now,
                session.getAbsoluteExpiresAt()
        );
        refreshTokenRepository.save(refreshToken);

        String accessToken = jwtTokenService.createAccessToken(user, session.getId(), now);
        InstructorApprovalStatus approvalStatus = resolveApprovalStatus(user);
        return new IssuedSession(accessToken, rawRefreshToken, jwtTokenService.getAccessTokenExpiresInSeconds(), user, approvalStatus);
    }

    @Transactional(noRollbackFor = com.skillcraft.exception.SkillCraftException.class)
    public IssuedSession rotateRefreshToken(String rawRefreshToken, Instant now) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw DomainExceptions.unauthorized("INVALID_REFRESH_TOKEN", "Refresh token is missing.");
        }

        String hash = TokenHashUtil.sha256Hex(rawRefreshToken);
        RefreshToken token = refreshTokenRepository.findWithSessionAndUserByTokenHash(hash)
                .orElseThrow(() -> DomainExceptions.unauthorized("INVALID_REFRESH_TOKEN", "Session is invalid or expired."));

        UserSession session = token.getSession();
        User user = session.getUser();

        // H6: Acquire per-session row lock first to enforce strict lock ordering (user_sessions -> refresh_tokens)
        // and prevent SQL Server deadlocks under concurrent refresh bursts.
        userSessionRepository.lockSessionRow(session.getId());

        // Replay detection: presenting an already-rotated token revokes the entire session family (D9)
        if (token.getUsedAt() != null) {
            session.revoke(SessionRevocationReason.TOKEN_REPLAY_DETECTED, now);
            userSessionRepository.save(session);
            refreshTokenRepository.revokeAllBySessionId(session.getId(), now);
            throw DomainExceptions.unauthorized("TOKEN_REPLAY_DETECTED", "Session terminated due to suspicious token reuse. Please log in again.");
        }

        if (token.getRevokedAt() != null
                || !now.isBefore(token.getExpiresAt())
                || !session.isActiveAt(now)
                || user.getAccountStatus() != AccountStatus.ACTIVE
                || !user.isEmailVerified()) {
            throw DomainExceptions.unauthorized("SESSION_EXPIRED", "Session has expired or been revoked. Please log in again.");
        }

        // H6: Atomic single-use consumption prevents concurrent refresh token forking under READ COMMITTED
        int consumed = refreshTokenRepository.markUsedAtomically(token.getId(), now);
        if (consumed == 0) {
            if (Boolean.TRUE.equals(refreshTokenRepository.isMarkedUsedInDb(token.getId()))) {
                session.revoke(SessionRevocationReason.TOKEN_REPLAY_DETECTED, now);
                userSessionRepository.save(session);
                refreshTokenRepository.revokeAllBySessionId(session.getId(), now);
                throw DomainExceptions.unauthorized("TOKEN_REPLAY_DETECTED", "Session terminated due to suspicious token reuse. Please log in again.");
            }
            throw DomainExceptions.unauthorized("SESSION_EXPIRED", "Session has expired or been revoked. Please log in again.");
        }

        session.slideActivity(now, jwtProperties.sessionIdleTimeoutMinutes());
        userSessionRepository.save(session);

        String nextRawRefreshToken = TokenHashUtil.generateOpaqueToken();
        RefreshToken nextToken = new RefreshToken(
                session,
                TokenHashUtil.sha256Hex(nextRawRefreshToken),
                now,
                session.getAbsoluteExpiresAt()
        );
        refreshTokenRepository.save(nextToken);

        String accessToken = jwtTokenService.createAccessToken(user, session.getId(), now);
        InstructorApprovalStatus approvalStatus = resolveApprovalStatus(user);
        return new IssuedSession(accessToken, nextRawRefreshToken, jwtTokenService.getAccessTokenExpiresInSeconds(), user, approvalStatus);
    }

    @Transactional
    public void revokeSession(UUID sessionId, SessionRevocationReason reason, Instant now) {
        userSessionRepository.findById(sessionId).ifPresent(session -> {
            session.revoke(reason, now);
            userSessionRepository.save(session);
            refreshTokenRepository.revokeAllBySessionId(sessionId, now);
        });
    }

    @Transactional
    public void revokeSessionByRefreshToken(String rawRefreshToken, SessionRevocationReason reason, Instant now) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = TokenHashUtil.sha256Hex(rawRefreshToken.trim());
        refreshTokenRepository.findWithSessionAndUserByTokenHash(hash).ifPresent(token -> {
            UserSession session = token.getSession();
            session.revoke(reason, now);
            userSessionRepository.save(session);
            refreshTokenRepository.revokeAllBySessionId(session.getId(), now);
        });
    }

    @Transactional
    public void revokeAllUserSessions(Long userId, SessionRevocationReason reason, Instant now) {
        userSessionRepository.revokeAllActiveByUserId(userId, reason, now);
        refreshTokenRepository.revokeAllByUserId(userId, now);
    }

    @Transactional
    public void recordHeartbeat(UUID sessionId, Instant now) {
        UserSession session = userSessionRepository.findById(sessionId)
                .orElseThrow(() -> DomainExceptions.unauthorized("SESSION_EXPIRED", "Session is no longer active."));
        if (!session.isActiveAt(now)) {
            throw DomainExceptions.unauthorized("SESSION_EXPIRED", "Session has expired.");
        }
        session.slideActivity(now, jwtProperties.sessionIdleTimeoutMinutes());
        userSessionRepository.save(session);
    }

    private InstructorApprovalStatus resolveApprovalStatus(User user) {
        if (user.getRole() != UserRole.INSTRUCTOR) {
            return null;
        }
        return instructorProfileRepository.findById(user.getId())
                .map(InstructorProfile::getApprovalStatus)
                .orElse(InstructorApprovalStatus.PENDING_VERIFICATION);
    }

    public record IssuedSession(
            String accessToken,
            String rawRefreshToken,
            long expiresInSeconds,
            User user,
            InstructorApprovalStatus instructorApprovalStatus
    ) {
    }
}
