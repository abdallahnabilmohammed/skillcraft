package com.skillcraft.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.auth.SessionRevocationReason;
import com.skillcraft.auth.SessionService;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.notification.AuthEmailEvent;
import com.skillcraft.notification.NotificationType;
import com.skillcraft.notification.NotificationWriter;
import com.skillcraft.user.AccountStatus;
import com.skillcraft.user.ApplicationStatus;
import com.skillcraft.user.InstructorApplication;
import com.skillcraft.user.InstructorApplicationRepository;
import com.skillcraft.user.InstructorApprovalStatus;
import com.skillcraft.user.InstructorProfile;
import com.skillcraft.user.InstructorProfileRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private InstructorProfileRepository instructorProfileRepository;

    @Mock
    private InstructorApplicationRepository instructorApplicationRepository;

    @Mock
    private SessionService sessionService;

    @Mock
    private InstructorDeactivationCascadeService cascadeService;

    @Mock
    private NotificationWriter notificationWriter;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private AdminUserService adminUserService;

    @BeforeEach
    void setUp() {
        adminUserService = new AdminUserService(
                userRepository,
                instructorProfileRepository,
                instructorApplicationRepository,
                sessionService,
                cascadeService,
                notificationWriter,
                eventPublisher,
                jdbcTemplate
        );
    }

    @Test
    void approveInstructorApplicationUpdatesStatusAndSendsInAppAndEmailNotifications() {
        Instant now = Instant.now();
        User admin = new User("admin@skillcraft.local", "$hash", "Admin", UserRole.ADMIN, now);
        admin.markEmailVerified(now);
        ReflectionTestUtils.setField(admin, "id", 1L);

        User instructor = new User("inst@example.com", "$hash", "Dr. Ada", UserRole.INSTRUCTOR, now);
        instructor.markEmailVerified(now);
        ReflectionTestUtils.setField(instructor, "id", 20L);

        InstructorProfile profile = new InstructorProfile(instructor, now);
        profile.markPendingApproval(now);
        InstructorApplication application = new InstructorApplication(instructor, now);
        ReflectionTestUtils.setField(application, "id", 99L);

        when(instructorApplicationRepository.findWithInstructorById(99L)).thenReturn(Optional.of(application));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(instructorProfileRepository.findById(20L)).thenReturn(Optional.of(profile));

        adminUserService.approveInstructorApplication(99L, 1L);

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.APPROVED);
        assertThat(profile.getApprovalStatus()).isEqualTo(InstructorApprovalStatus.APPROVED);
        verify(notificationWriter).write(
                eq(instructor),
                eq(NotificationType.INSTRUCTOR_APPROVED),
                any(),
                any(),
                eq("INSTRUCTOR_APPLICATION"),
                eq(99L),
                any(Instant.class)
        );
        verify(eventPublisher).publishEvent(any(AuthEmailEvent.class));
    }

    @Test
    void rejectInstructorApplicationRequiresReasonAndPropagatesReasonToNotifications() {
        Instant now = Instant.now();
        User admin = new User("admin@skillcraft.local", "$hash", "Admin", UserRole.ADMIN, now);
        ReflectionTestUtils.setField(admin, "id", 1L);

        User instructor = new User("inst@example.com", "$hash", "Dr. Ada", UserRole.INSTRUCTOR, now);
        instructor.markEmailVerified(now);
        ReflectionTestUtils.setField(instructor, "id", 20L);

        InstructorProfile profile = new InstructorProfile(instructor, now);
        profile.markPendingApproval(now);
        InstructorApplication application = new InstructorApplication(instructor, now);
        ReflectionTestUtils.setField(application, "id", 100L);

        when(instructorApplicationRepository.findWithInstructorById(100L)).thenReturn(Optional.of(application));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(instructorProfileRepository.findById(20L)).thenReturn(Optional.of(profile));

        adminUserService.rejectInstructorApplication(100L, 1L, "Insufficient teaching portfolio details.");

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(application.getRejectionReason()).isEqualTo("Insufficient teaching portfolio details.");
        assertThat(profile.getApprovalStatus()).isEqualTo(InstructorApprovalStatus.REJECTED);

        verify(notificationWriter).write(
                eq(instructor),
                eq(NotificationType.INSTRUCTOR_REJECTED),
                any(),
                contains("Insufficient teaching portfolio details."),
                eq("INSTRUCTOR_APPLICATION"),
                eq(100L),
                any(Instant.class)
        );

        ArgumentCaptor<AuthEmailEvent> emailCaptor = ArgumentCaptor.forClass(AuthEmailEvent.class);
        verify(eventPublisher).publishEvent(emailCaptor.capture());
        assertThat(emailCaptor.getValue().body()).contains("Insufficient teaching portfolio details.");
    }

    @Test
    void selfDeactivationIsBlocked() {
        assertThatThrownBy(() -> adminUserService.deactivateUser(1L, 1L))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(sce.getErrorCode()).isEqualTo("SELF_DEACTIVATION_FORBIDDEN");
                });
    }

    @Test
    void deactivateInstructorRevokesSessionsRunsCascadeAndEmailsPerFrAuth18() {
        Instant now = Instant.now();
        User admin = new User("admin@skillcraft.local", "$hash", "Admin", UserRole.ADMIN, now);
        ReflectionTestUtils.setField(admin, "id", 1L);

        User instructor = new User("inst@example.com", "$hash", "Instructor", UserRole.INSTRUCTOR, now);
        instructor.markEmailVerified(now);
        ReflectionTestUtils.setField(instructor, "id", 50L);
        int previousTokenVersion = instructor.getTokenVersion();

        when(userRepository.findById(50L)).thenReturn(Optional.of(instructor));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        adminUserService.deactivateUser(50L, 1L);

        assertThat(instructor.getAccountStatus()).isEqualTo(AccountStatus.DEACTIVATED);
        assertThat(instructor.getTokenVersion()).isEqualTo(previousTokenVersion + 1);
        verify(sessionService).revokeAllUserSessions(eq(50L), eq(SessionRevocationReason.ACCOUNT_DEACTIVATED), any(Instant.class));
        verify(cascadeService).cascadeInstructorDeactivation(eq(50L), eq(1L), any(Instant.class));
        verify(eventPublisher).publishEvent(any(AuthEmailEvent.class));
    }
}
