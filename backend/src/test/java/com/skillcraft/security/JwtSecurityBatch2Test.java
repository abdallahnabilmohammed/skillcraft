package com.skillcraft.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.auth.UserSession;
import com.skillcraft.auth.UserSessionRepository;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import jakarta.servlet.FilterChain;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.test.util.ReflectionTestUtils;

class JwtSecurityBatch2Test {

    private static final String TEST_SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes());

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void jwtDecoderEnforcesExpectedIssuerPerM51() {
        JwtConfig config = new JwtConfig();
        JwtProperties props = new JwtProperties(
                "skillcraft-backend", TEST_SECRET, 15, 120, 7, 5, "sc_refresh_token", false);
        SecretKey key = config.jwtSecretKey(props);
        JwtEncoder encoder = config.jwtEncoder(key);
        JwtDecoder decoder = config.jwtDecoder(key, props);

        Instant now = Instant.now();
        String validToken = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .issuer("skillcraft-backend")
                        .subject("10")
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(300))
                        .build()
        )).getTokenValue();

        assertThat(decoder.decode(validToken).getSubject()).isEqualTo("10");

        String wrongIssuerToken = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .issuer("untrusted-issuer")
                        .subject("10")
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(300))
                        .build()
        )).getTokenValue();

        assertThatThrownBy(() -> decoder.decode(wrongIssuerToken))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void filterHandlesMissingSidAndNonNumericTvWithoutThrowing500() throws Exception {
        JwtTokenService jwtTokenService = mock(JwtTokenService.class);
        UserSessionRepository sessionRepo = mock(UserSessionRepository.class);
        InstructorProfileRepository instRepo = mock(InstructorProfileRepository.class);
        JwtProperties props = new JwtProperties("skillcraft-backend", TEST_SECRET, 15, 120, 7, 5, "sc_refresh_token", false);

        JwtSessionAuthenticationFilter filter = new JwtSessionAuthenticationFilter(jwtTokenService, sessionRepo, instRepo, props);
        Instant now = Instant.now();

        // Missing sid claim -> must NOT throw NullPointerException
        Jwt missingSid = new Jwt("t1", now, now.plusSeconds(300), Map.of("alg", "HS256"), Map.of("sub", "10", "tv", 0));
        when(jwtTokenService.decode("t1")).thenReturn(missingSid);
        MockHttpServletRequest req1 = new MockHttpServletRequest();
        req1.addHeader(HttpHeaders.AUTHORIZATION, "Bearer t1");
        FilterChain chain1 = mock(FilterChain.class);
        filter.doFilter(req1, new MockHttpServletResponse(), chain1);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(chain1).doFilter(any(), any());

        // Non-numeric tv claim -> must NOT throw ClassCastException
        Jwt stringTv = new Jwt("t2", now, now.plusSeconds(300), Map.of("alg", "HS256"),
                Map.of("sub", "10", "sid", UUID.randomUUID().toString(), "tv", "zero"));
        when(jwtTokenService.decode("t2")).thenReturn(stringTv);
        MockHttpServletRequest req2 = new MockHttpServletRequest();
        req2.addHeader(HttpHeaders.AUTHORIZATION, "Bearer t2");
        FilterChain chain2 = mock(FilterChain.class);
        filter.doFilter(req2, new MockHttpServletResponse(), chain2);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(chain2).doFilter(any(), any());
    }

    @Test
    void filterToleratesTransientDbFailureDuringThrottledActivityUpdate() throws Exception {
        JwtTokenService jwtTokenService = mock(JwtTokenService.class);
        UserSessionRepository sessionRepo = mock(UserSessionRepository.class);
        InstructorProfileRepository instRepo = mock(InstructorProfileRepository.class);
        JwtProperties props = new JwtProperties("skillcraft-backend", TEST_SECRET, 15, 120, 7, 5, "sc_refresh_token", false);
        JwtSessionAuthenticationFilter filter = new JwtSessionAuthenticationFilter(jwtTokenService, sessionRepo, instRepo, props);

        Instant now = Instant.now();
        User user = new User("student@example.com", "$hash", "Student", UserRole.STUDENT, now.minusSeconds(3600));
        user.markEmailVerified(now.minusSeconds(3500));
        ReflectionTestUtils.setField(user, "id", 42L);
        UUID sessionId = UUID.randomUUID();
        UserSession session = new UserSession(
                sessionId, user, UUID.randomUUID(),
                now.minusSeconds(1000), now.plusSeconds(3600), now.plusSeconds(86400),
                "JUnit", "127.0.0.1"
        );

        Jwt validJwt = new Jwt("t3", now, now.plusSeconds(300), Map.of("alg", "HS256"),
                Map.of("sub", "42", "sid", sessionId.toString(), "tv", 0));
        when(jwtTokenService.decode("t3")).thenReturn(validJwt);
        when(sessionRepo.findWithUserById(sessionId)).thenReturn(Optional.of(session));
        when(sessionRepo.slideActivityIfStale(eq(sessionId), any(LocalDateTime.class), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenThrow(new DataAccessResourceFailureException("transient lock timeout"));

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader(HttpHeaders.AUTHORIZATION, "Bearer t3");
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, new MockHttpServletResponse(), chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        verify(sessionRepo).slideActivityIfStale(eq(sessionId), any(LocalDateTime.class), any(LocalDateTime.class), any(LocalDateTime.class));
        verify(chain).doFilter(any(), any());
    }
}
