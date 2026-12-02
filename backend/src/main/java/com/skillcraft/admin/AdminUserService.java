package com.skillcraft.admin;

import com.skillcraft.admin.dto.AdminStatsResponse;
import com.skillcraft.admin.dto.AdminUserSummary;
import com.skillcraft.admin.dto.InstructorApplicationSummary;
import com.skillcraft.auth.SessionRevocationReason;
import com.skillcraft.auth.SessionService;
import com.skillcraft.common.LikePatternUtil;
import com.skillcraft.common.PageResponse;
import com.skillcraft.exception.DomainExceptions;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminUserService {

    private final UserRepository userRepository;
    private final InstructorProfileRepository instructorProfileRepository;
    private final InstructorApplicationRepository instructorApplicationRepository;
    private final SessionService sessionService;
    private final InstructorDeactivationCascadeService instructorDeactivationCascadeService;
    private final NotificationWriter notificationWriter;
    private final ApplicationEventPublisher eventPublisher;
    private final JdbcTemplate jdbcTemplate;

    public AdminUserService(
            UserRepository userRepository,
            InstructorProfileRepository instructorProfileRepository,
            InstructorApplicationRepository instructorApplicationRepository,
            SessionService sessionService,
            InstructorDeactivationCascadeService instructorDeactivationCascadeService,
            NotificationWriter notificationWriter,
            ApplicationEventPublisher eventPublisher,
            JdbcTemplate jdbcTemplate
    ) {
        this.userRepository = userRepository;
        this.instructorProfileRepository = instructorProfileRepository;
        this.instructorApplicationRepository = instructorApplicationRepository;
        this.sessionService = sessionService;
        this.instructorDeactivationCascadeService = instructorDeactivationCascadeService;
        this.notificationWriter = notificationWriter;
        this.eventPublisher = eventPublisher;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public AdminStatsResponse getStats() {
        long totalStudents = userRepository.countByRole(UserRole.STUDENT);
        long totalInstructors = userRepository.countByRole(UserRole.INSTRUCTOR);
        Long publishedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.courses WHERE publication_status = N'PUBLISHED'",
                Long.class
        );
        return new AdminStatsResponse(
                totalStudents,
                totalInstructors,
                publishedCount != null ? publishedCount : 0L
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<InstructorApplicationSummary> listPendingInstructorApplications(Pageable pageable) {
        Page<InstructorApplicationSummary> page = instructorApplicationRepository
                .findByStatusOrderBySubmittedAtAsc(ApplicationStatus.PENDING, pageable)
                .map(app -> {
                    User instructor = app.getInstructor();
                    return new InstructorApplicationSummary(
                            app.getId(),
                            instructor.getId(),
                            instructor.getDisplayName(),
                            instructor.getEmail(),
                            instructor.isEmailVerified(),
                            app.getSubmittedAt()
                    );
                });
        return PageResponse.from(page);
    }

    @Transactional
    public void approveInstructorApplication(Long applicationId, Long adminUserId) {
        Instant now = Instant.now();
        InstructorApplication application = instructorApplicationRepository.findWithInstructorById(applicationId)
                .orElseThrow(() -> DomainExceptions.notFound("APPLICATION_NOT_FOUND", "Instructor application not found."));

        if (application.getStatus() != ApplicationStatus.PENDING) {
            throw DomainExceptions.conflict("APPLICATION_NOT_PENDING", "Only pending instructor applications can be approved.");
        }

        User admin = userRepository.findById(adminUserId)
                .orElseThrow(() -> DomainExceptions.notFound("ADMIN_NOT_FOUND", "Administrator account not found."));
        User instructor = application.getInstructor();

        if (!instructor.isEmailVerified()) {
            throw DomainExceptions.conflict("INSTRUCTOR_EMAIL_NOT_VERIFIED", "Instructor email address is not verified.");
        }
        if (instructor.getAccountStatus() != AccountStatus.ACTIVE) {
            throw DomainExceptions.conflict("INSTRUCTOR_DEACTIVATED", "Cannot approve a deactivated instructor account.");
        }

        InstructorProfile profile = instructorProfileRepository.findById(instructor.getId())
                .orElseThrow(() -> DomainExceptions.notFound("INSTRUCTOR_PROFILE_NOT_FOUND", "Instructor profile not found."));

        application.approve(admin, now);
        profile.markApproved(now);
        instructorApplicationRepository.save(application);
        instructorProfileRepository.save(profile);

        notificationWriter.write(
                instructor,
                NotificationType.INSTRUCTOR_APPROVED,
                "Instructor Application Approved",
                "Your SkillCraft instructor application has been approved. You now have full instructor access.",
                "INSTRUCTOR_APPLICATION",
                application.getId(),
                now
        );

        eventPublisher.publishEvent(new AuthEmailEvent(
                instructor.getEmail(),
                "SkillCraft — Instructor Application Approved",
                "Hello " + instructor.getDisplayName() + ",\n\n"
                        + "Congratulations! Your SkillCraft instructor application has been approved. "
                        + "You can now create and manage courses on SkillCraft."
        ));
    }

    @Transactional
    public void rejectInstructorApplication(Long applicationId, Long adminUserId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw DomainExceptions.badRequest("REJECTION_REASON_REQUIRED", "A rejection reason is required.");
        }

        Instant now = Instant.now();
        InstructorApplication application = instructorApplicationRepository.findWithInstructorById(applicationId)
                .orElseThrow(() -> DomainExceptions.notFound("APPLICATION_NOT_FOUND", "Instructor application not found."));

        if (application.getStatus() != ApplicationStatus.PENDING) {
            throw DomainExceptions.conflict("APPLICATION_NOT_PENDING", "Only pending instructor applications can be rejected.");
        }

        User admin = userRepository.findById(adminUserId)
                .orElseThrow(() -> DomainExceptions.notFound("ADMIN_NOT_FOUND", "Administrator account not found."));
        User instructor = application.getInstructor();

        InstructorProfile profile = instructorProfileRepository.findById(instructor.getId())
                .orElseThrow(() -> DomainExceptions.notFound("INSTRUCTOR_PROFILE_NOT_FOUND", "Instructor profile not found."));

        String trimmedReason = reason.trim();
        application.reject(admin, trimmedReason, now);
        profile.markRejected(now);
        instructorApplicationRepository.save(application);
        instructorProfileRepository.save(profile);

        notificationWriter.write(
                instructor,
                NotificationType.INSTRUCTOR_REJECTED,
                "Instructor Application Rejected",
                "Your SkillCraft instructor application was rejected. Reason: " + trimmedReason,
                "INSTRUCTOR_APPLICATION",
                application.getId(),
                now
        );

        eventPublisher.publishEvent(new AuthEmailEvent(
                instructor.getEmail(),
                "SkillCraft — Instructor Application Decision",
                "Hello " + instructor.getDisplayName() + ",\n\n"
                        + "Your SkillCraft instructor application was not approved at this time.\n"
                        + "Reason: " + trimmedReason + "\n\n"
                        + "You may update your profile and submit a new application."
        ));
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserSummary> listUsers(String q, UserRole role, AccountStatus status, Pageable pageable) {
        String query = LikePatternUtil.toLowerContainsPattern(q);
        Page<User> users = userRepository.searchUsers(query, role, status, pageable);

        List<Long> instructorIds = users.getContent().stream()
                .filter(u -> u.getRole() == UserRole.INSTRUCTOR)
                .map(User::getId)
                .toList();

        Map<Long, InstructorApprovalStatus> approvalStatuses = new HashMap<>();
        if (!instructorIds.isEmpty()) {
            for (InstructorProfile profile : instructorProfileRepository.findAllById(instructorIds)) {
                approvalStatuses.put(profile.getUserId(), profile.getApprovalStatus());
            }
        }

        Page<AdminUserSummary> summaryPage = users.map(u -> new AdminUserSummary(
                u.getId(),
                u.getDisplayName(),
                u.getEmail(),
                u.getRole(),
                u.isEmailVerified(),
                u.getAccountStatus(),
                u.getRole() == UserRole.INSTRUCTOR ? approvalStatuses.get(u.getId()) : null,
                u.getCreatedAt()
        ));
        return PageResponse.from(summaryPage);
    }

    @Transactional
    public void deactivateUser(Long targetUserId, Long adminUserId) {
        if (targetUserId.equals(adminUserId)) {
            throw DomainExceptions.badRequest(
                    "SELF_DEACTIVATION_FORBIDDEN",
                    "Administrators cannot deactivate their own account."
            );
        }

        Instant now = Instant.now();
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "User not found."));
        User admin = userRepository.findById(adminUserId)
                .orElseThrow(() -> DomainExceptions.notFound("ADMIN_NOT_FOUND", "Administrator account not found."));

        if (target.getAccountStatus() == AccountStatus.DEACTIVATED) {
            throw DomainExceptions.conflict("USER_ALREADY_DEACTIVATED", "User account is already deactivated.");
        }

        target.deactivate(admin, now);
        userRepository.save(target);
        sessionService.revokeAllUserSessions(target.getId(), SessionRevocationReason.ACCOUNT_DEACTIVATED, now);

        if (target.getRole() == UserRole.INSTRUCTOR) {
            instructorDeactivationCascadeService.cascadeInstructorDeactivation(target.getId(), admin.getId(), now);
        }

        eventPublisher.publishEvent(new AuthEmailEvent(
                target.getEmail(),
                "SkillCraft — Account Deactivated",
                "Hello " + target.getDisplayName() + ",\n\n"
                        + "Your SkillCraft account has been deactivated by an administrator and all active sessions have been terminated. "
                        + "Please contact support if you believe this was done in error."
        ));
    }

    @Transactional
    public void reactivateUser(Long targetUserId, Long adminUserId) {
        Instant now = Instant.now();
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "User not found."));

        if (target.getAccountStatus() == AccountStatus.ACTIVE) {
            throw DomainExceptions.conflict("USER_ALREADY_ACTIVE", "User account is already active.");
        }

        target.reactivate(now);
        userRepository.save(target);

        eventPublisher.publishEvent(new AuthEmailEvent(
                target.getEmail(),
                "SkillCraft — Account Reactivated",
                "Hello " + target.getDisplayName() + ",\n\n"
                        + "Your SkillCraft account has been reactivated by an administrator. "
                        + "You may now log in again."
        ));
    }
}
