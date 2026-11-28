package com.skillcraft.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.auth.dto.CancelPendingRegistrationRequest;
import com.skillcraft.auth.dto.LoginRequest;
import com.skillcraft.auth.dto.RegisterRequest;
import com.skillcraft.auth.dto.ResetPasswordRequest;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.notification.AuthEmailEvent;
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
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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

        LoginRequest badRequest = new LoginRequest("student@example.com", "wrongpass", null);
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authService.login(badRequest, "JUnit", "127.0.0.1"))
                    .isInstanceOf(SkillCraftException.class)
                    .satisfies(ex -> assertThat(((SkillCraftException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
        }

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
    void cancelPendingRegistrationRemovesUnverifiedStubPerD4() {
        Instant now = Instant.now();
        User unverified = new User("stub@example.com", "$hash", "Stub", UserRole.STUDENT, now);
        ReflectionTestUtils.setField(unverified, "id", 31L);

        when(userRepository.findByEmailNormalized("stub@example.com")).thenReturn(Optional.of(unverified));
        when(passwordEncoder.matches("password123", "$hash")).thenReturn(true);

        authService.cancelPendingRegistration(new CancelPendingRegistrationRequest("stub@example.com", "password123", null));

        verify(verificationTokenRepository).deleteByUserId(31L);
        verify(studentProfileRepository).deleteById(31L);
        verify(userRepository).delete(unverified);
    }
}
