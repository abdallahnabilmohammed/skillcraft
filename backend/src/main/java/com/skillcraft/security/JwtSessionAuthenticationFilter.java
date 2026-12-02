package com.skillcraft.security;

import com.skillcraft.auth.UserSession;
import com.skillcraft.auth.UserSessionRepository;
import com.skillcraft.user.AccountStatus;
import com.skillcraft.user.InstructorApprovalStatus;
import com.skillcraft.user.InstructorProfile;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtSessionAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtSessionAuthenticationFilter.class);

    private final JwtTokenService jwtTokenService;
    private final UserSessionRepository userSessionRepository;
    private final InstructorProfileRepository instructorProfileRepository;
    private final JwtProperties jwtProperties;

    public JwtSessionAuthenticationFilter(
            JwtTokenService jwtTokenService,
            UserSessionRepository userSessionRepository,
            InstructorProfileRepository instructorProfileRepository,
            JwtProperties jwtProperties
    ) {
        this.jwtTokenService = jwtTokenService;
        this.userSessionRepository = userSessionRepository;
        this.instructorProfileRepository = instructorProfileRepository;
        this.jwtProperties = jwtProperties;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String rawToken = resolveAccessToken(request);
        if (rawToken == null || rawToken.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            Jwt jwt = jwtTokenService.decode(rawToken);
            String subject = jwt.getSubject();
            String sidClaim = jwt.getClaimAsString(JwtTokenService.CLAIM_SESSION_ID);
            Object rawTvClaim = jwt.getClaim(JwtTokenService.CLAIM_TOKEN_VERSION);
            if (subject == null || subject.isBlank()
                    || sidClaim == null || sidClaim.isBlank()
                    || !(rawTvClaim instanceof Number tvClaim)) {
                filterChain.doFilter(request, response);
                return;
            }
            Long userId = Long.valueOf(subject.trim());
            UUID sessionId = UUID.fromString(sidClaim.trim());
            int tokenVersion = tvClaim.intValue();
            Instant now = Instant.now();

            Optional<UserSession> sessionOpt = userSessionRepository.findWithUserById(sessionId);
            if (sessionOpt.isEmpty()) {
                filterChain.doFilter(request, response);
                return;
            }

            UserSession session = sessionOpt.get();
            User user = session.getUser();

            boolean valid = user.getId().equals(userId)
                    && user.getAccountStatus() == AccountStatus.ACTIVE
                    && user.isEmailVerified()
                    && user.getTokenVersion() == tokenVersion
                    && session.isActiveAt(now);

            if (!valid) {
                filterChain.doFilter(request, response);
                return;
            }

            // Write-throttled atomic sliding activity update (D9 & M5.1: avoid DB write per call and avoid 500 on transient contention)
            long throttleSeconds = jwtProperties.activityWriteThrottleMinutes() * 60L;
            if (session.getLastActivityAt().plusSeconds(throttleSeconds).isBefore(now)) {
                LocalDateTime utcNow = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
                LocalDateTime candidateIdleUtc = LocalDateTime.ofInstant(
                        now.plusSeconds(jwtProperties.sessionIdleTimeoutMinutes() * 60L), ZoneOffset.UTC);
                LocalDateTime thresholdUtc = LocalDateTime.ofInstant(now.minusSeconds(throttleSeconds), ZoneOffset.UTC);
                try {
                    userSessionRepository.slideActivityIfStale(session.getId(), utcNow, candidateIdleUtc, thresholdUtc);
                } catch (DataAccessException ex) {
                    log.warn("Failed to record throttled sliding activity for session {}: {}", session.getId(), ex.getMessage());
                }
            }

            InstructorApprovalStatus approvalStatus = null;
            if (user.getRole() == UserRole.INSTRUCTOR) {
                approvalStatus = instructorProfileRepository.findById(user.getId())
                        .map(InstructorProfile::getApprovalStatus)
                        .orElse(InstructorApprovalStatus.PENDING_VERIFICATION);
            }

            SkillCraftPrincipal principal = new SkillCraftPrincipal(
                    user.getId(),
                    user.getEmail(),
                    user.getRole(),
                    approvalStatus,
                    session.getId(),
                    user.getTokenVersion()
            );

            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    principal,
                    null,
                    principal.getAuthorities()
            );
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (JwtException | IllegalArgumentException ignored) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }

    private static String resolveAccessToken(HttpServletRequest request) {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7).trim();
        }
        // C3: Allow scoped HttpOnly media cookie ONLY on safe read-only GET/HEAD media file endpoints
        String method = request.getMethod();
        String uri = request.getRequestURI();
        if (("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method))
                && uri != null
                && uri.startsWith("/api/v1/media/files/")) {
            Cookie[] cookies = request.getCookies();
            if (cookies != null) {
                for (Cookie cookie : cookies) {
                    if (CookieHelper.MEDIA_COOKIE_NAME.equals(cookie.getName())
                            && cookie.getValue() != null
                            && !cookie.getValue().isBlank()) {
                        return cookie.getValue().trim();
                    }
                }
            }
        }
        return null;
    }
}
