package com.skillcraft.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.auth.dto.CancelPendingRegistrationRequest;
import com.skillcraft.auth.dto.ForgotPasswordRequest;
import com.skillcraft.auth.dto.LoginRequest;
import com.skillcraft.auth.dto.RegisterRequest;
import com.skillcraft.auth.dto.ResendVerificationRequest;
import com.skillcraft.auth.dto.ResetPasswordRequest;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.notification.AuthEmailEvent;
import com.skillcraft.security.PasswordPolicy;
import com.skillcraft.security.TokenHashUtil;
import com.skillcraft.user.InstructorApplication;
import com.skillcraft.user.InstructorApplicationRepository;
import com.skillcraft.user.InstructorApprovalStatus;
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
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private StudentProfileRepository studentProfileRepository;

    @Mock
    private InstructorProfileRepository instructorProfileRepository;

    @Mock
    private InstructorApplicationRepository instructorApplicationRepository;

    @Mock
    private VerificationTokenRepository verificationTokenRepository;

    @Mock
    private SessionService sessionService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private EntityManager entityManager;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository,
                studentProfileRepository,
                instructorProfileRepository,
                instructorApplicationRepository,
                verificationTokenRepository,
                sessionService,
                passwordEncoder,
                eventPublisher,
                entityManager,
                "http://localhost:5173"
        );
    }

    @Test
    void registerStudentCreatesUserProfileTokenAndPublishesVerificationEmail() {
        RegisterRequest req = new RegisterRequest("Alice Learner", "Alice@Example.com", "password123", "password123");
        when(userRepository.existsByEmailNormalized("alice@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("$2a$12$encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            ReflectionTestUtils.setField(u, "id", 10L);
            return u;
        });

        authService.register(req, UserRole.STUDENT, "127.0.0.1");

        verify(studentProfileRepository).save(any(StudentProfile.class));
        verify(verificationTokenRepository).save(any(VerificationToken.class));

        ArgumentCaptor<AuthEmailEvent> eventCaptor = ArgumentCaptor.forClass(AuthEmailEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().recipientEmail()).isEqualTo("Alice@Example.com");
        assertThat(eventCaptor.getValue().body()).contains("http://localhost:5173/verify-email?token=");
    }

    @Test
    void registerRejectsDuplicateEmailCaseInsensitivelyPerFrAuth14() {
        RegisterRequest req = new RegisterRequest("Alice", "ALICE@example.com", "password123", "password123");
        when(userRepository.existsByEmailNormalized("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(req, UserRole.STUDENT, "127.0.0.1"))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(sce.getErrorCode()).isEqualTo("EMAIL_ALREADY_REGISTERED");
                });
    }

    @Test
    void verifyEmailForInstructorEntersAdminApprovalQueue() {
        Instant now = Instant.now();
        User instructor = new User("inst@example.com", "$hash", "Prof Bob", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(instructor, "id", 22L);
        InstructorProfile profile = new InstructorProfile(instructor, now);

        String rawToken = "raw-verify-token";
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);
        VerificationToken token = new VerificationToken(
                instructor,
                VerificationTokenType.EMAIL_VERIFICATION,
                tokenHash,
                now.minusSeconds(60),
                now.plusSeconds(3600),
                "127.0.0.1"
        );

        when(verificationTokenRepository.findWithUserByTokenHashAndTokenType(tokenHash, VerificationTokenType.EMAIL_VERIFICATION))
                .thenReturn(Optional.of(token));
        when(instructorProfileRepository.findById(22L)).thenReturn(Optional.of(profile));

        authService.verifyEmail(rawToken);

        assertThat(instructor.isEmailVerified()).isTrue();
        assertThat(profile.getApprovalStatus()).isEqualTo(InstructorApprovalStatus.PENDING_APPROVAL);
        verify(instructorApplicationRepository).save(any(InstructorApplication.class));
        assertThat(token.getUsedAt()).isNotNull();
    }

    @Test
    void loginLocksAccountAfterFiveConsecutiveFailuresPerFrAuth10() {
        Instant now = Instant.now();
        User user = new User("student@example.com", "$hash", "Sam", UserRole.STUDENT, now);
        user.markEmailVerified(now);
        ReflectionTestUtils.setField(user, "id", 5L);

        when(userRepository.findByEmailNormalized("student@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrongpass", "$hash")).thenReturn(false);
        when(userRepository.recordFailedLoginAttemptAtomically(eq(5L), any(LocalDateTime.class), eq(5), any(LocalDateTime.class)))
                .thenAnswer(inv -> {
                    user.recordFailedLogin(Instant.now(), 5, 15);
                    return 1;
                });

        LoginRequest badRequest = new LoginRequest("student@example.com", "wrongpass", null);
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authService.login(badRequest, "JUnit", "127.0.0.1"))
                    .isInstanceOf(SkillCraftException.class)
                    .satisfies(ex -> assertThat(((SkillCraftException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
        }

        verify(userRepository, times(5))
                .recordFailedLoginAttemptAtomically(eq(5L), any(LocalDateTime.class), eq(5), any(LocalDateTime.class));
        verify(userRepository, never()).save(user);
        assertThat(user.getFailedLoginAttempts()).isEqualTo((byte) 5);
        assertThat(user.isLocked(Instant.now())).isTrue();

        assertThatThrownBy(() -> authService.login(badRequest, "JUnit", "127.0.0.1"))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.LOCKED);
                    assertThat(sce.getErrorCode()).isEqualTo("ACCOUNT_LOCKED");
                });
    }

    @Test
    void loginRejectsOversizedPasswordOver72Utf8BytesWithoutCallingRealHashMatch() {
        Instant now = Instant.now();
        User user = new User("student@example.com", "$realHash", "Sam", UserRole.STUDENT, now);
        user.markEmailVerified(now);
        ReflectionTestUtils.setField(user, "id", 6L);
        String oversized = "a".repeat(73);

        when(userRepository.findByEmailNormalized("student@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("student@example.com", oversized, null), "JUnit", "127.0.0.1"))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(sce.getErrorCode()).isEqualTo("INVALID_CREDENTIALS");
                });

        verify(passwordEncoder, never()).matches(eq(oversized), eq("$realHash"));
        verify(userRepository).recordFailedLoginAttemptAtomically(eq(6L), any(LocalDateTime.class), eq(5), any(LocalDateTime.class));
    }

    @Test
    void loginRevealsUnverifiedEmailOnlyAfterPasswordMatchesPerFrAuth09() {
        Instant now = Instant.now();
        User unverified = new User("new@example.com", "$hash", "New User", UserRole.STUDENT, now);
        ReflectionTestUtils.setField(unverified, "id", 8L);

        when(userRepository.findByEmailNormalized("new@example.com")).thenReturn(Optional.of(unverified));
        when(passwordEncoder.matches("wrongpass", "$hash")).thenReturn(false);
        when(passwordEncoder.matches("correct123", "$hash")).thenReturn(true);

        // Wrong password -> generic 401 (does not reveal unverified status)
        assertThatThrownBy(() -> authService.login(new LoginRequest("new@example.com", "wrongpass", null), "JUnit", "127.0.0.1"))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(sce.getErrorCode()).isEqualTo("INVALID_CREDENTIALS");
                });

        // Correct password -> 403 EMAIL_NOT_VERIFIED
        assertThatThrownBy(() -> authService.login(new LoginRequest("new@example.com", "correct123", null), "JUnit", "127.0.0.1"))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(sce.getErrorCode()).isEqualTo("EMAIL_NOT_VERIFIED");
                });
    }

    @Test
    void passwordResetLiftsLockoutBumpsTokenVersionRevokesSessionsAndEmailsPerFrAuth11() {
        Instant now = Instant.now();
        User user = new User("locked@example.com", "$oldhash", "Locked User", UserRole.STUDENT, now);
        user.markEmailVerified(now);
        ReflectionTestUtils.setField(user, "id", 15L);
        for (int i = 0; i < 5; i++) {
            user.recordFailedLogin(now, 5, 15);
        }
        assertThat(user.isLocked(now)).isTrue();
        int prevTokenVersion = user.getTokenVersion();

        String rawToken = "reset-secret-token";
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);
        VerificationToken token = new VerificationToken(
                user,
                VerificationTokenType.PASSWORD_RESET,
                tokenHash,
                now.minusSeconds(30),
                now.plusSeconds(3600),
                "127.0.0.1"
        );

        when(verificationTokenRepository.findWithUserByTokenHashAndTokenType(tokenHash, VerificationTokenType.PASSWORD_RESET))
                .thenReturn(Optional.of(token));
        when(passwordEncoder.encode("newPassword123")).thenReturn("$newhash");

        authService.resetPassword(new ResetPasswordRequest(rawToken, "newPassword123", "newPassword123"));

        assertThat(user.isLocked(Instant.now())).isFalse();
        assertThat(user.getFailedLoginAttempts()).isEqualTo((byte) 0);
        assertThat(user.getTokenVersion()).isEqualTo(prevTokenVersion + 1);
        assertThat(user.getPasswordHash()).isEqualTo("$newhash");
        verify(sessionService).revokeAllUserSessions(eq(15L), eq(SessionRevocationReason.PASSWORD_RESET), any(Instant.class));
        verify(eventPublisher).publishEvent(any(AuthEmailEvent.class));
    }

    @Test
    void cancelPendingRegistrationRemovesUnverifiedStudentWithChildFirstFlushPerD4AndA7() {
        Instant now = Instant.now();
        User unverified = new User("stub@example.com", "$hash", "Stub", UserRole.STUDENT, now);
        ReflectionTestUtils.setField(unverified, "id", 31L);

        when(userRepository.findByEmailNormalized("stub@example.com")).thenReturn(Optional.of(unverified));
        when(passwordEncoder.matches("password123", "$hash")).thenReturn(true);

        authService.cancelPendingRegistration(new CancelPendingRegistrationRequest("stub@example.com", "password123", null));

        InOrder order = inOrder(verificationTokenRepository, studentProfileRepository, entityManager, userRepository);
        order.verify(verificationTokenRepository).deleteByUserId(31L);
        order.verify(studentProfileRepository).deleteById(31L);
        order.verify(entityManager).flush();
        order.verify(userRepository).delete(unverified);
        order.verify(entityManager).flush();
    }

    @Test
    void cancelPendingRegistrationRemovesUnverifiedInstructorWithChildFirstFlushPerD4AndA7() {
        Instant now = Instant.now();
        User unverified = new User("inststub@example.com", "$hash", "Inst Stub", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(unverified, "id", 32L);

        String rawToken = "valid-inst-cancel-token";
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);
        VerificationToken token = new VerificationToken(
                unverified, VerificationTokenType.EMAIL_VERIFICATION, tokenHash,
                now.minusSeconds(30), now.plusSeconds(3600), "127.0.0.1");
        when(verificationTokenRepository.findWithUserByTokenHashAndTokenType(tokenHash, VerificationTokenType.EMAIL_VERIFICATION))
                .thenReturn(Optional.of(token));

        authService.cancelPendingRegistration(new CancelPendingRegistrationRequest(null, null, rawToken));

        InOrder order = inOrder(verificationTokenRepository, instructorApplicationRepository, instructorProfileRepository, entityManager, userRepository);
        order.verify(verificationTokenRepository).deleteByUserId(32L);
        order.verify(instructorApplicationRepository).deleteByInstructorId(32L);
        order.verify(instructorProfileRepository).deleteById(32L);
        order.verify(entityManager).flush();
        order.verify(userRepository).delete(unverified);
        order.verify(entityManager).flush();
    }

    @Test
    void cancelPendingRegistrationRejectsVerifiedAdminDeactivatedAndMissingUniformlyWithoutCheckingRealHash() {
        Instant now = Instant.now();
        User admin = new User("admin@example.com", "$adminRealHash", "Admin", UserRole.ADMIN, now);
        admin.markEmailVerified(now);
        ReflectionTestUtils.setField(admin, "id", 1L);

        User verifiedStudent = new User("verified@example.com", "$studentRealHash", "Verified", UserRole.STUDENT, now);
        verifiedStudent.markEmailVerified(now);
        ReflectionTestUtils.setField(verifiedStudent, "id", 41L);

        User verifiedInstructor = new User("vinst@example.com", "$instRealHash", "VInst", UserRole.INSTRUCTOR, now);
        verifiedInstructor.markEmailVerified(now);
        ReflectionTestUtils.setField(verifiedInstructor, "id", 42L);

        User deactivatedUnverified = new User("deact@example.com", "$deactRealHash", "Deact", UserRole.STUDENT, now);
        deactivatedUnverified.deactivate(admin, now);
        ReflectionTestUtils.setField(deactivatedUnverified, "id", 43L);

        when(userRepository.findByEmailNormalized("missing@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmailNormalized("admin@example.com")).thenReturn(Optional.of(admin));
        when(userRepository.findByEmailNormalized("verified@example.com")).thenReturn(Optional.of(verifiedStudent));
        when(userRepository.findByEmailNormalized("vinst@example.com")).thenReturn(Optional.of(verifiedInstructor));
        when(userRepository.findByEmailNormalized("deact@example.com")).thenReturn(Optional.of(deactivatedUnverified));

        for (String email : new String[]{"missing@example.com", "admin@example.com", "verified@example.com", "vinst@example.com", "deact@example.com"}) {
            assertThatThrownBy(() -> authService.cancelPendingRegistration(
                    new CancelPendingRegistrationRequest(email, "anyPassword123", null)))
                    .isInstanceOf(SkillCraftException.class)
                    .satisfies(ex -> {
                        SkillCraftException sce = (SkillCraftException) ex;
                        assertThat(sce.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                        assertThat(sce.getErrorCode()).isEqualTo("INVALID_CREDENTIALS");
                    });
        }

        verify(passwordEncoder, times(5)).matches(any(), eq(PasswordPolicy.DUMMY_BCRYPT_HASH));
        verify(passwordEncoder, never()).matches(any(), eq("$adminRealHash"));
        verify(passwordEncoder, never()).matches(any(), eq("$studentRealHash"));
        verify(passwordEncoder, never()).matches(any(), eq("$instRealHash"));
        verify(passwordEncoder, never()).matches(any(), eq("$deactRealHash"));
        verify(userRepository, never()).recordFailedLoginAttemptAtomically(any(), any(), anyInt(), any());
        verify(userRepository, never()).delete(any());
    }

    @Test
    void cancelPendingRegistrationEnforcesLockoutAndPersistsFailuresForEligibleUnverifiedAccount() {
        Instant now = Instant.now();
        User unverified = new User("unv@example.com", "$unvHash", "Unv", UserRole.STUDENT, now);
        ReflectionTestUtils.setField(unverified, "id", 50L);

        when(userRepository.findByEmailNormalized("unv@example.com")).thenReturn(Optional.of(unverified));
        when(passwordEncoder.matches("wrongpass", "$unvHash")).thenReturn(false);

        assertThatThrownBy(() -> authService.cancelPendingRegistration(
                new CancelPendingRegistrationRequest("unv@example.com", "wrongpass", null)))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(sce.getErrorCode()).isEqualTo("INVALID_CREDENTIALS");
                });

        verify(userRepository).recordFailedLoginAttemptAtomically(eq(50L), any(LocalDateTime.class), eq(5), any(LocalDateTime.class));

        for (int i = 0; i < 5; i++) {
            unverified.recordFailedLogin(now, 5, 15);
        }

        assertThatThrownBy(() -> authService.cancelPendingRegistration(
                new CancelPendingRegistrationRequest("unv@example.com", "wrongpass", null)))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.LOCKED);
                    assertThat(sce.getErrorCode()).isEqualTo("ACCOUNT_LOCKED");
                });
    }

    @Test
    void cancelPendingRegistrationViaTokenRejectsDeactivatedAccountWith403() {
        Instant now = Instant.now();
        User admin = new User("admin@example.com", "$hash", "Admin", UserRole.ADMIN, now);
        User deactivated = new User("deact@example.com", "$hash", "Deact", UserRole.STUDENT, now);
        deactivated.deactivate(admin, now);
        ReflectionTestUtils.setField(deactivated, "id", 55L);

        String rawToken = "deact-cancel-token";
        String hash = TokenHashUtil.sha256Hex(rawToken);
        VerificationToken token = new VerificationToken(
                deactivated, VerificationTokenType.EMAIL_VERIFICATION, hash,
                now.minusSeconds(30), now.plusSeconds(3600), "127.0.0.1");

        when(verificationTokenRepository.findWithUserByTokenHashAndTokenType(hash, VerificationTokenType.EMAIL_VERIFICATION))
                .thenReturn(Optional.of(token));

        assertThatThrownBy(() -> authService.cancelPendingRegistration(new CancelPendingRegistrationRequest(null, null, rawToken)))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(sce.getErrorCode()).isEqualTo("ACCOUNT_DEACTIVATED");
                });
        verify(userRepository, never()).delete(any());
    }

    @Test
    void resendVerificationAndForgotPasswordSuppressPerUserCooldownsToPreventEnumerationPerM3() {
        Instant now = Instant.now();
        User unverified = new User("unv@example.com", "$hash", "Unv", UserRole.STUDENT, now);
        ReflectionTestUtils.setField(unverified, "id", 60L);
        VerificationToken recentVerify = new VerificationToken(
                unverified, VerificationTokenType.EMAIL_VERIFICATION, "a".repeat(64),
                now.minusSeconds(10), now.plusSeconds(3590), "127.0.0.1");

        when(userRepository.findByEmailNormalized("unv@example.com")).thenReturn(Optional.of(unverified));
        when(verificationTokenRepository.findTopByUserIdAndTokenTypeOrderByCreatedAtDesc(60L, VerificationTokenType.EMAIL_VERIFICATION))
                .thenReturn(Optional.of(recentVerify));

        authService.resendVerificationEmail(new ResendVerificationRequest("unv@example.com"), "127.0.0.1");
        verify(eventPublisher, never()).publishEvent(any());

        User verified = new User("ver@example.com", "$hash", "Ver", UserRole.STUDENT, now);
        verified.markEmailVerified(now);
        ReflectionTestUtils.setField(verified, "id", 61L);
        VerificationToken recentReset = new VerificationToken(
                verified, VerificationTokenType.PASSWORD_RESET, "b".repeat(64),
                now.minusSeconds(10), now.plusSeconds(3590), "127.0.0.1");

        when(verificationTokenRepository.countByRequestedIpAndTokenTypeAndCreatedAtAfter(eq("127.0.0.1"), eq(VerificationTokenType.PASSWORD_RESET), any()))
                .thenReturn(0L);
        when(userRepository.findByEmailNormalized("ver@example.com")).thenReturn(Optional.of(verified));
        when(verificationTokenRepository.findTopByUserIdAndTokenTypeOrderByCreatedAtDesc(61L, VerificationTokenType.PASSWORD_RESET))
                .thenReturn(Optional.of(recentReset));

        authService.requestPasswordRecovery(new ForgotPasswordRequest("ver@example.com"), "127.0.0.1");
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void loginPerformsDummyBcryptMatchOnUnknownEmailToReduceTimingLeakPerM3() {
        when(userRepository.findByEmailNormalized("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "anyPass123", null), "JUnit", "127.0.0.1"))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> assertThat(((SkillCraftException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        verify(passwordEncoder).matches(any(), eq(PasswordPolicy.DUMMY_BCRYPT_HASH));
    }
}
