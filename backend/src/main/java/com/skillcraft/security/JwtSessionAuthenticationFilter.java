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
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtSessionAuthenticationFilter extends OncePerRequestFilter {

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
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String rawToken = authHeader.substring(7).trim();
        if (rawToken.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            Jwt jwt = jwtTokenService.decode(rawToken);
            Long userId = Long.valueOf(jwt.getSubject());
            UUID sessionId = UUID.fromString(jwt.getClaimAsString(JwtTokenService.CLAIM_SESSION_ID));
            Number tvClaim = jwt.getClaim(JwtTokenService.CLAIM_TOKEN_VERSION);
            if (tvClaim == null) {
                filterChain.doFilter(request, response);
                return;
            }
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

            // Write-throttled sliding activity update (D9: avoid DB write on every single API call)
            long throttleSeconds = jwtProperties.activityWriteThrottleMinutes() * 60L;
            if (session.getLastActivityAt().plusSeconds(throttleSeconds).isBefore(now)) {
                session.slideActivity(now, jwtProperties.sessionIdleTimeoutMinutes());
                userSessionRepository.save(session);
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
}
