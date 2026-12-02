package com.skillcraft.auth;

import com.skillcraft.auth.dto.CancelPendingRegistrationRequest;
import com.skillcraft.auth.dto.ForgotPasswordRequest;
import com.skillcraft.auth.dto.LoginRequest;
import com.skillcraft.auth.dto.RegisterRequest;
import com.skillcraft.auth.dto.ResendVerificationRequest;
import com.skillcraft.auth.dto.ResetPasswordRequest;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.notification.AuthEmailEvent;
import com.skillcraft.security.PasswordPolicy;
import com.skillcraft.security.TokenHashUtil;
import com.skillcraft.user.AccountStatus;
import com.skillcraft.user.InstructorApplication;
import com.skillcraft.user.InstructorApplicationRepository;
import com.skillcraft.user.InstructorProfile;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.StudentProfile;
import com.skillcraft.user.StudentProfileRepository;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import com.skillcraft.user.UserRole;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final int MAX_FAILED_LOGIN_ATTEMPTS = 5;
    private static final long LOCKOUT_MINUTES = 15L;
    private static final long TOKEN_EXPIRY_HOURS = 1L;
    private static final long RESEND_COOLDOWN_SECONDS = 60L;
    private static final int PASSWORD_RESET_MAX_PER_HOUR = 5;

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final InstructorProfileRepository instructorProfileRepository;
    private final InstructorApplicationRepository instructorApplicationRepository;
    private final VerificationTokenRepository verificationTokenRepository;
    private final SessionService sessionService;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final EntityManager entityManager;
    private final String frontendBaseUrl;

    public AuthService(
            UserRepository userRepository,
            StudentProfileRepository studentProfileRepository,
            InstructorProfileRepository instructorProfileRepository,
            InstructorApplicationRepository instructorApplicationRepository,
            VerificationTokenRepository verificationTokenRepository,
            SessionService sessionService,
            PasswordEncoder passwordEncoder,
            ApplicationEventPublisher eventPublisher,
            EntityManager entityManager,
            @Value("${skillcraft.frontend.base-url:http://localhost:5173}") String frontendBaseUrl
    ) {
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.instructorProfileRepository = instructorProfileRepository;
        this.instructorApplicationRepository = instructorApplicationRepository;
        this.verificationTokenRepository = verificationTokenRepository;
        this.sessionService = sessionService;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
        this.entityManager = entityManager;
        this.frontendBaseUrl = frontendBaseUrl.endsWith("/")
                ? frontendBaseUrl.substring(0, frontendBaseUrl.length() - 1)
                : frontendBaseUrl;
    }

    @Transactional
    public void register(RegisterRequest request, UserRole role, String clientIp) {
        if (role != UserRole.STUDENT && role != UserRole.INSTRUCTOR) {
            throw DomainExceptions.forbidden("INVALID_REGISTRATION_ROLE", "Public registration is permitted only for students and instructors.");
        }
        validatePasswordConfirmation(request.password(), request.passwordConfirmation());

        String normalizedEmail = User.normalizeEmail(request.email());
        if (userRepository.existsByEmailNormalized(normalizedEmail)) {
            // FR-AUTH-14: explicitly inform user and direct to login or password recovery
            throw DomainExceptions.conflict(
                    "EMAIL_ALREADY_REGISTERED",
                    "This email address is already registered. Please log in or use password recovery."
            );
        }

        Instant now = Instant.now();
        String passwordHash = passwordEncoder.encode(request.password());
        User user = userRepository.save(new User(request.email(), passwordHash, request.displayName(), role, now));

        if (role == UserRole.STUDENT) {
            studentProfileRepository.save(new StudentProfile(user, now));
        } else {
            instructorProfileRepository.save(new InstructorProfile(user, now));
        }

        issueVerificationEmailToken(user, clientIp, now);
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        Instant now = Instant.now();
        String hash = TokenHashUtil.sha256Hex(rawToken.trim());

        VerificationToken token = verificationTokenRepository
                .findWithUserByTokenHashAndTokenType(hash, VerificationTokenType.EMAIL_VERIFICATION)
                .orElseThrow(() -> DomainExceptions.badRequest("INVALID_VERIFICATION_TOKEN", "Verification link is invalid or has already been used."));

        if (!token.isUsableAt(now)) {
            throw DomainExceptions.badRequest("EXPIRED_VERIFICATION_TOKEN", "Verification link has expired or is no longer valid.");
        }

        User user = token.getUser();
        token.markUsed(now);
        verificationTokenRepository.save(token);

        if (!user.isEmailVerified()) {
            user.markEmailVerified(now);
            userRepository.save(user);

            // FR-AUTH-08: instructor accounts enter admin approval queue after email verification
            if (user.getRole() == UserRole.INSTRUCTOR) {
                InstructorProfile profile = instructorProfileRepository.findById(user.getId())
                        .orElseGet(() -> new InstructorProfile(user, now));
                profile.markPendingApproval(now);
                instructorProfileRepository.save(profile);
                instructorApplicationRepository.save(new InstructorApplication(user, now));
            }
        }
    }

    @Transactional
    public void resendVerificationEmail(ResendVerificationRequest request, String clientIp) {
        Instant now = Instant.now();
        String normalizedEmail = User.normalizeEmail(request.email());
        Optional<User> userOpt = userRepository.findByEmailNormalized(normalizedEmail);
        if (userOpt.isEmpty()) {
            return;
        }
        User user = userOpt.get();
        if (user.isEmailVerified() || user.getAccountStatus() != AccountStatus.ACTIVE) {
            return;
        }

        Optional<VerificationToken> latest = verificationTokenRepository
                .findTopByUserIdAndTokenTypeOrderByCreatedAtDesc(user.getId(), VerificationTokenType.EMAIL_VERIFICATION);
        if (latest.isPresent() && latest.get().getCreatedAt().plusSeconds(RESEND_COOLDOWN_SECONDS).isAfter(now)) {
            // M3: Return silently during per-user cooldown to avoid leaking unverified account status
            return;
        }

        verificationTokenRepository.invalidateActiveTokens(user.getId(), VerificationTokenType.EMAIL_VERIFICATION, now);
        issueVerificationEmailToken(user, clientIp, now);
    }

    @Transactional(noRollbackFor = com.skillcraft.exception.SkillCraftException.class)
    public void cancelPendingRegistration(CancelPendingRegistrationRequest request) {
        User targetUser;
        Instant now = Instant.now();

        if (request.token() != null && !request.token().isBlank()) {
            String hash = TokenHashUtil.sha256Hex(request.token().trim());
            VerificationToken token = verificationTokenRepository
                    .findWithUserByTokenHashAndTokenType(hash, VerificationTokenType.EMAIL_VERIFICATION)
                    .orElseThrow(() -> DomainExceptions.badRequest("INVALID_VERIFICATION_TOKEN", "Invalid verification token."));
            if (!token.isUsableAt(now)) {
                throw DomainExceptions.badRequest("EXPIRED_VERIFICATION_TOKEN", "Verification token is no longer active.");
            }
            targetUser = token.getUser();
            if (targetUser.getAccountStatus() != AccountStatus.ACTIVE) {
                throw DomainExceptions.forbidden("ACCOUNT_DEACTIVATED", "Account is deactivated.");
            }
            if (targetUser.isEmailVerified() || targetUser.getRole() == UserRole.ADMIN) {
                throw DomainExceptions.conflict("CANNOT_CANCEL_VERIFIED_ACCOUNT", "Only unverified registrations can be cancelled.");
            }
        } else if (request.email() != null && !request.email().isBlank()
                && request.password() != null && !request.password().isBlank()) {
            Optional<User> candidateOpt = userRepository.findByEmailNormalized(User.normalizeEmail(request.email()));
            if (candidateOpt.isEmpty()) {
                PasswordPolicy.performDummyMatch(passwordEncoder);
                throw DomainExceptions.unauthorized("INVALID_CREDENTIALS", "Invalid email or password.");
            }
            User candidate = candidateOpt.get();
            if (candidate.isEmailVerified()
                    || candidate.getRole() == UserRole.ADMIN
                    || candidate.getAccountStatus() != AccountStatus.ACTIVE) {
                PasswordPolicy.performDummyMatch(passwordEncoder);
                throw DomainExceptions.unauthorized("INVALID_CREDENTIALS", "Invalid email or password.");
            }
            if (candidate.isLocked(now)) {
                throw DomainExceptions.locked(
                        "ACCOUNT_LOCKED",
                        "Account is temporarily locked after repeated failed login attempts. Try again later or reset your password."
                );
            }
            if (!PasswordPolicy.matchesSafely(passwordEncoder, request.password(), candidate.getPasswordHash())) {
                if (!PasswordPolicy.isWithinUtf8ByteLimit(request.password())) {
                    PasswordPolicy.performDummyMatch(passwordEncoder);
                }
                recordFailedLoginAtomically(candidate.getId(), now);
                throw DomainExceptions.unauthorized("INVALID_CREDENTIALS", "Invalid email or password.");
            }
            targetUser = candidate;
        } else {
            throw DomainExceptions.badRequest(
                    "PROOF_REQUIRED",
                    "Provide either your email and password or your active verification token to cancel pending registration."
            );
        }

        // D4 & A7: controlled removal of unused unverified stub account with child-first flush
        verificationTokenRepository.deleteByUserId(targetUser.getId());
        if (targetUser.getRole() == UserRole.STUDENT) {
            studentProfileRepository.deleteById(targetUser.getId());
        } else if (targetUser.getRole() == UserRole.INSTRUCTOR) {
            instructorApplicationRepository.deleteByInstructorId(targetUser.getId());
            instructorProfileRepository.deleteById(targetUser.getId());
        }
        entityManager.flush();
        userRepository.delete(targetUser);
        entityManager.flush();
    }

    @Transactional(noRollbackFor = com.skillcraft.exception.SkillCraftException.class)
    public SessionService.IssuedSession login(LoginRequest request, String userAgent, String clientIp) {
        Instant now = Instant.now();
        String normalizedEmail = User.normalizeEmail(request.email());

        Optional<User> userOpt = userRepository.findByEmailNormalized(normalizedEmail);
        if (userOpt.isEmpty()) {
            // M3: Equalize BCrypt-12 timing for non-existent emails
            PasswordPolicy.performDummyMatch(passwordEncoder);
            throw DomainExceptions.unauthorized("INVALID_CREDENTIALS", "Invalid email or password.");
        }
        User user = userOpt.get();

        if (user.isLocked(now)) {
            throw DomainExceptions.locked(
                    "ACCOUNT_LOCKED",
                    "Account is temporarily locked after repeated failed login attempts. Try again later or reset your password."
            );
        }

        if (!PasswordPolicy.matchesSafely(passwordEncoder, request.password(), user.getPasswordHash())) {
            if (!PasswordPolicy.isWithinUtf8ByteLimit(request.password())) {
                PasswordPolicy.performDummyMatch(passwordEncoder);
            }
            recordFailedLoginAtomically(user.getId(), now);
            throw DomainExceptions.unauthorized("INVALID_CREDENTIALS", "Invalid email or password.");
        }

        // Only reveal unverified or deactivated status AFTER password verification (NFR-SEC-04 & FR-AUTH-09)
        if (user.getFailedLoginAttempts() != 0 || user.getLockedUntil() != null) {
            userRepository.clearLoginFailuresAtomically(user.getId(), LocalDateTime.ofInstant(now, ZoneOffset.UTC));
        }

        if (!user.isEmailVerified()) {
            throw DomainExceptions.forbidden(
                    "EMAIL_NOT_VERIFIED",
                    "Please verify your email address before logging in."
            );
        }

        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw DomainExceptions.forbidden(
                    "ACCOUNT_DEACTIVATED",
                    "Your account has been deactivated. Please contact an administrator."
            );
        }

        return sessionService.createSession(user, userAgent, clientIp, now);
    }

    @Transactional
    public void requestPasswordRecovery(ForgotPasswordRequest request, String clientIp) {
        Instant now = Instant.now();
        Instant oneHourAgo = now.minusSeconds(3600L);

        // IP-level rate limit (D9: 5/hr)
        if (clientIp != null && !clientIp.isBlank()) {
            long ipCount = verificationTokenRepository.countByRequestedIpAndTokenTypeAndCreatedAtAfter(
                    clientIp.trim(),
                    VerificationTokenType.PASSWORD_RESET,
                    oneHourAgo
            );
            if (ipCount >= PASSWORD_RESET_MAX_PER_HOUR) {
                throw DomainExceptions.tooManyRequests(
                        "PASSWORD_RESET_RATE_LIMIT",
                        "Too many password recovery requests. Please try again later."
                );
            }
        }

        Optional<User> userOpt = userRepository.findByEmailNormalized(User.normalizeEmail(request.email()));
        if (userOpt.isEmpty()) {
            return; // Non-enumerating response
        }

        User user = userOpt.get();
        if (user.getAccountStatus() != AccountStatus.ACTIVE || !user.isEmailVerified()) {
            return;
        }

        Optional<VerificationToken> latest = verificationTokenRepository
                .findTopByUserIdAndTokenTypeOrderByCreatedAtDesc(user.getId(), VerificationTokenType.PASSWORD_RESET);
        if (latest.isPresent() && latest.get().getCreatedAt().plusSeconds(RESEND_COOLDOWN_SECONDS).isAfter(now)) {
            // M3: Return silently on per-user cooldown so verified account status is not enumerated
            return;
        }

        long userHourCount = verificationTokenRepository.countByUserIdAndTokenTypeAndCreatedAtAfter(
                user.getId(),
                VerificationTokenType.PASSWORD_RESET,
                oneHourAgo
        );
        if (userHourCount >= PASSWORD_RESET_MAX_PER_HOUR) {
            // M3: Return silently on per-user hourly cap; IP-level limit above still enforces visible 429
            return;
        }

        verificationTokenRepository.invalidateActiveTokens(user.getId(), VerificationTokenType.PASSWORD_RESET, now);
        String rawToken = TokenHashUtil.generateOpaqueToken();
        VerificationToken token = new VerificationToken(
                user,
                VerificationTokenType.PASSWORD_RESET,
                TokenHashUtil.sha256Hex(rawToken),
                now,
                now.plusSeconds(TOKEN_EXPIRY_HOURS * 3600L),
                clientIp
        );
        verificationTokenRepository.save(token);

        String resetLink = frontendBaseUrl + "/reset-password?token=" + rawToken;
        eventPublisher.publishEvent(new AuthEmailEvent(
                user.getEmail(),
                "SkillCraft — Password Recovery",
                "Hello " + user.getDisplayName() + ",\n\n"
                        + "Use the following single-use link (valid for 1 hour) to reset your SkillCraft password:\n"
                        + resetLink + "\n\n"
                        + "If you did not request this, you can safely ignore this email."
        ));
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        validatePasswordConfirmation(request.newPassword(), request.newPasswordConfirmation());
        Instant now = Instant.now();
        String hash = TokenHashUtil.sha256Hex(request.token().trim());

        VerificationToken token = verificationTokenRepository
                .findWithUserByTokenHashAndTokenType(hash, VerificationTokenType.PASSWORD_RESET)
                .orElseThrow(() -> DomainExceptions.badRequest("INVALID_RESET_TOKEN", "Password reset link is invalid or already used."));

        if (!token.isUsableAt(now)) {
            throw DomainExceptions.badRequest("EXPIRED_RESET_TOKEN", "Password reset link has expired or is no longer valid.");
        }

        User user = token.getUser();
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw DomainExceptions.forbidden("ACCOUNT_DEACTIVATED", "Account is deactivated.");
        }

        token.markUsed(now);
        verificationTokenRepository.save(token);

        // FR-AUTH-11: lifts lock, invalidates existing sessions, requires new login, sends email
        user.changePasswordAndBumpTokenVersion(passwordEncoder.encode(request.newPassword()), now);
        userRepository.save(user);
        sessionService.revokeAllUserSessions(user.getId(), SessionRevocationReason.PASSWORD_RESET, now);

        eventPublisher.publishEvent(new AuthEmailEvent(
                user.getEmail(),
                "SkillCraft — Password Reset Successful",
                "Hello " + user.getDisplayName() + ",\n\n"
                        + "Your SkillCraft password has been reset successfully. "
                        + "All existing sessions have been invalidated and any login lockout has been lifted. "
                        + "Please log in again with your new password."
        ));
    }

    private void recordFailedLoginAtomically(Long userId, Instant now) {
        LocalDateTime utcNow = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        LocalDateTime lockUntilUtc = LocalDateTime.ofInstant(now.plusSeconds(LOCKOUT_MINUTES * 60L), ZoneOffset.UTC);
        userRepository.recordFailedLoginAttemptAtomically(userId, utcNow, MAX_FAILED_LOGIN_ATTEMPTS, lockUntilUtc);
    }

    private void issueVerificationEmailToken(User user, String clientIp, Instant now) {
        String rawToken = TokenHashUtil.generateOpaqueToken();
        VerificationToken token = new VerificationToken(
                user,
                VerificationTokenType.EMAIL_VERIFICATION,
                TokenHashUtil.sha256Hex(rawToken),
                now,
                now.plusSeconds(TOKEN_EXPIRY_HOURS * 3600L),
                clientIp
        );
        verificationTokenRepository.save(token);

        String verifyLink = frontendBaseUrl + "/verify-email?token=" + rawToken;
        eventPublisher.publishEvent(new AuthEmailEvent(
                user.getEmail(),
                "SkillCraft — Verify Your Email Address",
                "Welcome to SkillCraft, " + user.getDisplayName() + "!\n\n"
                        + "Please verify your email address using this single-use link (valid for 1 hour):\n"
                        + verifyLink + "\n"
        ));
    }

    public static void validatePasswordConfirmation(String password, String confirmation) {
        if (password == null || password.length() < PasswordPolicy.MIN_PASSWORD_LENGTH) {
            throw DomainExceptions.badRequest("WEAK_PASSWORD", "Password must contain at least 8 characters.");
        }
        if (!PasswordPolicy.isWithinUtf8ByteLimit(password)) {
            throw DomainExceptions.badRequest("PASSWORD_TOO_LONG", "Password must not exceed 72 UTF-8 bytes.");
        }
        if (!password.equals(confirmation)) {
            throw DomainExceptions.badRequest("PASSWORD_MISMATCH", "Password and password confirmation do not match.");
        }
    }
}
