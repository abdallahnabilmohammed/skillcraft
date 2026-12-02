package com.skillcraft.auth;

import com.skillcraft.auth.dto.AuthResponse;
import com.skillcraft.auth.dto.CancelPendingRegistrationRequest;
import com.skillcraft.auth.dto.ForgotPasswordRequest;
import com.skillcraft.auth.dto.LoginRequest;
import com.skillcraft.auth.dto.RegisterRequest;
import com.skillcraft.auth.dto.ResendVerificationRequest;
import com.skillcraft.auth.dto.ResetPasswordRequest;
import com.skillcraft.auth.dto.VerifyTokenRequest;
import com.skillcraft.common.MessageResponse;
import com.skillcraft.security.CookieHelper;
import com.skillcraft.security.SkillCraftPrincipal;
import com.skillcraft.user.UserRole;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final SessionService sessionService;
    private final CookieHelper cookieHelper;

    public AuthController(
            AuthService authService,
            SessionService sessionService,
            CookieHelper cookieHelper
    ) {
        this.authService = authService;
        this.sessionService = sessionService;
        this.cookieHelper = cookieHelper;
    }

    @PostMapping("/register/student")
    public ResponseEntity<MessageResponse> registerStudent(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        authService.register(request, UserRole.STUDENT, extractClientIp(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new MessageResponse("Registration successful. Please verify your email address."));
    }

    @PostMapping("/register/instructor")
    public ResponseEntity<MessageResponse> registerInstructor(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        authService.register(request, UserRole.INSTRUCTOR, extractClientIp(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new MessageResponse("Instructor registration submitted. Verify your email, then await administrator approval."));
    }

    @PostMapping("/verify-email")
    public ResponseEntity<MessageResponse> verifyEmail(@Valid @RequestBody VerifyTokenRequest request) {
        authService.verifyEmail(request.token());
        return ResponseEntity.ok(new MessageResponse("Email verified successfully."));
    }

    @PostMapping("/verify-email/resend")
    public ResponseEntity<MessageResponse> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request,
            HttpServletRequest httpRequest
    ) {
        authService.resendVerificationEmail(request, extractClientIp(httpRequest));
        return ResponseEntity.ok(new MessageResponse("If an unverified account exists for this email, a new verification link has been sent."));
    }

    @DeleteMapping("/verify-email/pending")
    public ResponseEntity<MessageResponse> cancelPendingRegistration(
            @Valid @RequestBody CancelPendingRegistrationRequest request
    ) {
        authService.cancelPendingRegistration(request);
        return ResponseEntity.ok(new MessageResponse("Pending unverified registration has been cancelled."));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        SessionService.IssuedSession issued = authService.login(
                request,
                httpRequest.getHeader("User-Agent"),
                extractClientIp(httpRequest)
        );
        cookieHelper.addRefreshTokenCookie(httpResponse, issued.rawRefreshToken());
        cookieHelper.addMediaTokenCookie(httpResponse, issued.accessToken());
        return ResponseEntity.ok(toAuthResponse(issued));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String rawRefreshToken = cookieHelper.extractRefreshToken(httpRequest).orElse(null);
        try {
            SessionService.IssuedSession rotated = sessionService.rotateRefreshToken(rawRefreshToken, Instant.now());
            cookieHelper.addRefreshTokenCookie(httpResponse, rotated.rawRefreshToken());
            cookieHelper.addMediaTokenCookie(httpResponse, rotated.accessToken());
            return ResponseEntity.ok(toAuthResponse(rotated));
        } catch (RuntimeException ex) {
            cookieHelper.clearRefreshTokenCookie(httpResponse);
            cookieHelper.clearMediaTokenCookie(httpResponse);
            throw ex;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<MessageResponse> logout(
            @AuthenticationPrincipal(errorOnInvalidType = false) SkillCraftPrincipal principal,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        Instant now = Instant.now();
        if (principal != null) {
            sessionService.revokeSession(principal.sessionId(), SessionRevocationReason.LOGOUT, now);
        } else {
            cookieHelper.extractRefreshToken(httpRequest)
                    .ifPresent(rawRefresh -> sessionService.revokeSessionByRefreshToken(
                            rawRefresh, SessionRevocationReason.LOGOUT, now));
        }
        cookieHelper.clearRefreshTokenCookie(httpResponse);
        cookieHelper.clearMediaTokenCookie(httpResponse);
        return ResponseEntity.ok(new MessageResponse("Logged out successfully."));
    }

    @PostMapping("/heartbeat")
    public ResponseEntity<Void> heartbeat(@AuthenticationPrincipal SkillCraftPrincipal principal) {
        sessionService.recordHeartbeat(principal.sessionId(), Instant.now());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password/forgot")
    public ResponseEntity<MessageResponse> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        authService.requestPasswordRecovery(request, extractClientIp(httpRequest));
        return ResponseEntity.ok(new MessageResponse("If an eligible account exists for this email, a password recovery link has been sent."));
    }

    @PostMapping("/password/reset")
    public ResponseEntity<MessageResponse> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletResponse httpResponse
    ) {
        authService.resetPassword(request);
        cookieHelper.clearRefreshTokenCookie(httpResponse);
        cookieHelper.clearMediaTokenCookie(httpResponse);
        return ResponseEntity.ok(new MessageResponse("Password reset successful. Please log in with your new password."));
    }

    private static AuthResponse toAuthResponse(SessionService.IssuedSession issued) {
        return new AuthResponse(
                issued.accessToken(),
                "Bearer",
                issued.expiresInSeconds(),
                issued.user().getId(),
                issued.user().getDisplayName(),
                issued.user().getEmail(),
                issued.user().getRole(),
                issued.instructorApprovalStatus()
        );
    }

    private static String extractClientIp(HttpServletRequest request) {
        // H3: Never blindly trust client-supplied X-Forwarded-For; rely on Servlet remoteAddr
        // (configured via Spring Boot server.forward-headers-strategy when behind trusted proxies).
        return request.getRemoteAddr();
    }
}
