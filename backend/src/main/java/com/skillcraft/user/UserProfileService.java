package com.skillcraft.user;

import com.skillcraft.auth.AuthService;
import com.skillcraft.auth.EmailChangeRequest;
import com.skillcraft.auth.EmailChangeRequestRepository;
import com.skillcraft.auth.EmailChangeStatus;
import com.skillcraft.auth.SessionRevocationReason;
import com.skillcraft.auth.SessionService;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.media.MediaCategory;
import com.skillcraft.media.MediaFile;
import com.skillcraft.media.MediaService;
import com.skillcraft.notification.AuthEmailEvent;
import com.skillcraft.security.PasswordPolicy;
import com.skillcraft.user.dto.ChangePasswordRequest;
import com.skillcraft.user.dto.MeResponse;
import com.skillcraft.user.dto.UpdateProfileRequest;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class UserProfileService {

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final InstructorProfileRepository instructorProfileRepository;
    private final InstructorApplicationRepository instructorApplicationRepository;
    private final EmailChangeRequestRepository emailChangeRequestRepository;
    private final MediaService mediaService;
    private final SessionService sessionService;
    private final PasswordEncoder passwordEncoder;
    private final PasswordChangeRateLimiter passwordChangeRateLimiter;
    private final ApplicationEventPublisher eventPublisher;

    public UserProfileService(
            UserRepository userRepository,
            StudentProfileRepository studentProfileRepository,
            InstructorProfileRepository instructorProfileRepository,
            InstructorApplicationRepository instructorApplicationRepository,
            EmailChangeRequestRepository emailChangeRequestRepository,
            MediaService mediaService,
            SessionService sessionService,
            PasswordEncoder passwordEncoder,
            PasswordChangeRateLimiter passwordChangeRateLimiter,
            ApplicationEventPublisher eventPublisher
    ) {
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.instructorProfileRepository = instructorProfileRepository;
        this.instructorApplicationRepository = instructorApplicationRepository;
        this.emailChangeRequestRepository = emailChangeRequestRepository;
        this.mediaService = mediaService;
        this.sessionService = sessionService;
        this.passwordEncoder = passwordEncoder;
        this.passwordChangeRateLimiter = passwordChangeRateLimiter;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public MeResponse getMe(Long userId) {
        Instant now = Instant.now();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "User not found."));

        String pendingEmailChange = emailChangeRequestRepository
                .findByUserIdAndStatus(userId, EmailChangeStatus.PENDING)
                .filter(req -> now.isBefore(req.getExpiresAt()))
                .map(EmailChangeRequest::getNewEmail)
                .orElse(null);

        UUID avatarPublicId = null;
        Integer completedCoursesCount = null;
        Byte profileLevel = null;
        Long cumulativeXp = null;
        String bio = null;
        InstructorApprovalStatus approvalStatus = null;
        String latestRejectionReason = null;

        if (user.getRole() == UserRole.STUDENT) {
            StudentProfile profile = studentProfileRepository.findWithAvatarByUserId(userId).orElse(null);
            if (profile != null) {
                avatarPublicId = profile.getAvatarMedia() != null ? profile.getAvatarMedia().getPublicId() : null;
                completedCoursesCount = profile.getCompletedCoursesCount();
                profileLevel = profile.getProfileLevel();
                cumulativeXp = profile.getCumulativeXp();
            } else {
                completedCoursesCount = 0;
                cumulativeXp = 0L;
            }
        } else if (user.getRole() == UserRole.INSTRUCTOR) {
            InstructorProfile profile = instructorProfileRepository.findWithAvatarByUserId(userId).orElse(null);
            if (profile != null) {
                avatarPublicId = profile.getAvatarMedia() != null ? profile.getAvatarMedia().getPublicId() : null;
                bio = profile.getBio();
                approvalStatus = profile.getApprovalStatus();
            } else {
                approvalStatus = InstructorApprovalStatus.PENDING_VERIFICATION;
            }
            if (approvalStatus == InstructorApprovalStatus.REJECTED) {
                latestRejectionReason = instructorApplicationRepository
                        .findTopByInstructorIdOrderBySubmittedAtDesc(userId)
                        .filter(app -> app.getStatus() == ApplicationStatus.REJECTED)
                        .map(InstructorApplication::getRejectionReason)
                        .orElse(null);
            }
        }

        return new MeResponse(
                user.getId(),
                user.getDisplayName(),
                user.getEmail(),
                user.getRole(),
                user.isEmailVerified(),
                user.getAccountStatus(),
                avatarPublicId,
                pendingEmailChange,
                completedCoursesCount,
                profileLevel,
                cumulativeXp,
                bio,
                approvalStatus,
                latestRejectionReason,
                user.getCreatedAt()
        );
    }

    @Transactional
    public MeResponse updateProfile(Long userId, UpdateProfileRequest request) {
        Instant now = Instant.now();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "User not found."));

        if (user.getRole() != UserRole.STUDENT && user.getRole() != UserRole.INSTRUCTOR) {
            throw DomainExceptions.forbidden(
                    "PROFILE_EDIT_NOT_ALLOWED",
                    "Only students and instructors can edit profile information."
            );
        }

        user.updateDisplayName(request.displayName(), now);
        userRepository.save(user);

        if (user.getRole() == UserRole.INSTRUCTOR) {
            InstructorProfile profile = instructorProfileRepository.findById(userId)
                    .orElseGet(() -> new InstructorProfile(user, now));
            profile.updateBio(request.bio(), now);
            instructorProfileRepository.save(profile);
        }

        return getMe(userId);
    }

    @Transactional
    public MeResponse uploadAvatar(Long userId, MultipartFile file) {
        Instant now = Instant.now();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "User not found."));

        if (user.getRole() != UserRole.STUDENT && user.getRole() != UserRole.INSTRUCTOR) {
            throw DomainExceptions.forbidden(
                    "AVATAR_UPLOAD_NOT_ALLOWED",
                    "Only students and instructors can upload profile images."
            );
        }

        MediaFile uploaded = mediaService.upload(file, MediaCategory.PROFILE_IMAGE, user);

        if (user.getRole() == UserRole.STUDENT) {
            StudentProfile profile = studentProfileRepository.findById(userId)
                    .orElseGet(() -> new StudentProfile(user, now));
            profile.updateAvatar(uploaded, now);
            studentProfileRepository.save(profile);
        } else {
            InstructorProfile profile = instructorProfileRepository.findById(userId)
                    .orElseGet(() -> new InstructorProfile(user, now));
            profile.updateAvatar(uploaded, now);
            instructorProfileRepository.save(profile);
        }

        return getMe(userId);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        passwordChangeRateLimiter.acquireAttemptPermit(userId);
        boolean settled = false;
        try {
            Instant now = Instant.now();
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "User not found."));

            if (!PasswordPolicy.matchesSafely(passwordEncoder, request.currentPassword(), user.getPasswordHash())) {
                passwordChangeRateLimiter.recordFailure(userId);
                settled = true;
                throw DomainExceptions.badRequest("INVALID_CURRENT_PASSWORD", "Current password is incorrect.");
            }

            passwordChangeRateLimiter.recordSuccess(userId);
            settled = true;

            AuthService.validatePasswordConfirmation(request.newPassword(), request.newPasswordConfirmation());

            user.changePasswordAndBumpTokenVersion(passwordEncoder.encode(request.newPassword()), now);
            userRepository.save(user);
            sessionService.revokeAllUserSessions(userId, SessionRevocationReason.PASSWORD_CHANGED, now);

            eventPublisher.publishEvent(new AuthEmailEvent(
                    user.getEmail(),
                    "SkillCraft — Password Changed",
                    "Hello " + user.getDisplayName() + ",\n\n"
                            + "Your SkillCraft password has been changed successfully. "
                            + "For your security, all active sessions have been signed out. "
                            + "Please log in again with your new password."
            ));
        } finally {
            if (!settled) {
                passwordChangeRateLimiter.releaseAbortedPermit(userId);
            }
        }
    }

    @Transactional
    public MeResponse reapplyAsInstructor(Long userId) {
        Instant now = Instant.now();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "User not found."));

        if (user.getRole() != UserRole.INSTRUCTOR) {
            throw DomainExceptions.forbidden("INSTRUCTOR_ROLE_REQUIRED", "Only instructors can re-apply for approval.");
        }
        if (!user.isEmailVerified()) {
            throw DomainExceptions.forbidden("EMAIL_NOT_VERIFIED", "Email must be verified before applying.");
        }
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw DomainExceptions.forbidden("ACCOUNT_DEACTIVATED", "Deactivated accounts cannot re-apply.");
        }

        InstructorProfile profile = instructorProfileRepository.findById(userId)
                .orElseThrow(() -> DomainExceptions.notFound("INSTRUCTOR_PROFILE_NOT_FOUND", "Instructor profile not found."));

        if (profile.getApprovalStatus() != InstructorApprovalStatus.REJECTED) {
            throw DomainExceptions.conflict(
                    "REAPPLY_NOT_ALLOWED",
                    "You can only re-apply when your instructor application status is REJECTED."
            );
        }

        if (instructorApplicationRepository.existsByInstructorIdAndStatus(userId, ApplicationStatus.PENDING)) {
            throw DomainExceptions.conflict(
                    "PENDING_APPLICATION_EXISTS",
                    "An instructor application is already pending review."
            );
        }

        // D5: insert new PENDING application while preserving previous rejection history
        instructorApplicationRepository.save(new InstructorApplication(user, now));
        profile.markPendingApproval(now);
        instructorProfileRepository.save(profile);

        return getMe(userId);
    }
}
