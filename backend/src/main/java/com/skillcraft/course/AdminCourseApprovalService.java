package com.skillcraft.course;

import com.skillcraft.common.PageResponse;
import com.skillcraft.course.dto.AdminCourseSubmissionSummaryResponse;
import com.skillcraft.course.dto.CourseVersionDetailResponse;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.notification.AuthEmailEvent;
import com.skillcraft.notification.NotificationType;
import com.skillcraft.notification.NotificationWriter;
import com.skillcraft.user.AccountStatus;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminCourseApprovalService {

    private final CourseRepository courseRepository;
    private final CourseVersionRepository courseVersionRepository;
    private final LessonRepository lessonRepository;
    private final UserRepository userRepository;
    private final CourseSubmissionValidator submissionValidator;
    private final CourseVersionSnapshotService snapshotService;
    private final CourseLifecycleCascadeService cascadeService;
    private final NotificationWriter notificationWriter;
    private final ApplicationEventPublisher eventPublisher;

    public AdminCourseApprovalService(
            CourseRepository courseRepository,
            CourseVersionRepository courseVersionRepository,
            LessonRepository lessonRepository,
            UserRepository userRepository,
            CourseSubmissionValidator submissionValidator,
            CourseVersionSnapshotService snapshotService,
            CourseLifecycleCascadeService cascadeService,
            NotificationWriter notificationWriter,
            ApplicationEventPublisher eventPublisher
    ) {
        this.courseRepository = courseRepository;
        this.courseVersionRepository = courseVersionRepository;
        this.lessonRepository = lessonRepository;
        this.userRepository = userRepository;
        this.submissionValidator = submissionValidator;
        this.snapshotService = snapshotService;
        this.cascadeService = cascadeService;
        this.notificationWriter = notificationWriter;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminCourseSubmissionSummaryResponse> listPendingSubmissions(Pageable pageable) {
        Page<CourseVersion> page = courseVersionRepository
                .findByApprovalStatusOrderBySubmittedAtAsc(CourseVersionApprovalStatus.PENDING, pageable);

        List<Long> versionIds = page.getContent().stream().map(CourseVersion::getId).toList();
        Map<Long, Long> lessonCounts = new HashMap<>();
        if (!versionIds.isEmpty()) {
            for (Object[] row : lessonRepository.countLessonsByVersionIds(versionIds)) {
                lessonCounts.put((Long) row[0], (Long) row[1]);
            }
        }

        Page<AdminCourseSubmissionSummaryResponse> mapped = page.map(v -> {
            Course c = v.getCourse();
            User instructor = c.getInstructor();
            return new AdminCourseSubmissionSummaryResponse(
                    c.getId(),
                    v.getId(),
                    v.getVersionNumber(),
                    v.getVersionNumber() > 1,
                    v.getName(),
                    v.getCategory().getName(),
                    Byte.toUnsignedInt(v.getDifficultyLevel()),
                    instructor.getId(),
                    instructor.getDisplayName(),
                    instructor.getEmail(),
                    lessonCounts.getOrDefault(v.getId(), 0L),
                    v.getTotalRequiredLessonXp(),
                    v.getSubmittedAt()
            );
        });
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public CourseVersionDetailResponse getSubmissionDetail(Long versionId) {
        CourseVersion version = courseVersionRepository.findDetailedById(versionId)
                .orElseThrow(() -> DomainExceptions.notFound("COURSE_VERSION_NOT_FOUND", "Course submission not found."));
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse approveSubmission(Long versionId, Long adminUserId) {
        Instant now = Instant.now();
        CourseVersion version = courseVersionRepository.findDetailedById(versionId)
                .orElseThrow(() -> DomainExceptions.notFound("COURSE_VERSION_NOT_FOUND", "Course submission not found."));

        if (version.getApprovalStatus() != CourseVersionApprovalStatus.PENDING) {
            throw DomainExceptions.conflict(
                    "SUBMISSION_NOT_PENDING",
                    "Only PENDING course submissions can be approved."
            );
        }

        Course course = version.getCourse();
        User instructor = course.getInstructor();
        if (instructor.getAccountStatus() != AccountStatus.ACTIVE) {
            throw DomainExceptions.conflict(
                    "INSTRUCTOR_DEACTIVATED",
                    "Cannot approve a course submission for a deactivated instructor."
            );
        }

        User admin = userRepository.findById(adminUserId)
                .orElseThrow(() -> DomainExceptions.notFound("ADMIN_NOT_FOUND", "Administrator account not found."));

        int totalRequiredXp = submissionValidator.validateForSubmissionOrApproval(version);
        boolean isUpdateVersion = course.isHasEverBeenPublished() && course.getCurrentPublishedVersionId() != null;

        // Archive previous live version BEFORE approving new one (UX_course_versions_one_live)
        if (isUpdateVersion) {
            CourseVersion previousLive = courseVersionRepository
                    .findByCourseIdAndApprovalStatus(course.getId(), CourseVersionApprovalStatus.APPROVED_PUBLISHED)
                    .orElse(null);
            if (previousLive != null) {
                previousLive.archivePublished(now);
                courseVersionRepository.saveAndFlush(previousLive);
            }
        }

        version.approve(admin, totalRequiredXp, now);
        courseVersionRepository.saveAndFlush(version);

        if (course.getPublicationStatus() == CoursePublicationStatus.DRAFT_ONLY) {
            course.publishInitialVersion(version.getId(), version.getReviewedAt());
        } else {
            course.updateCurrentPublishedVersion(version.getId(), version.getReviewedAt());
        }
        courseRepository.saveAndFlush(course);

        if (isUpdateVersion) {
            cascadeService.migrateIncompleteEnrollmentsOnVersionUpdate(
                    course.getId(),
                    version.getName(),
                    totalRequiredXp,
                    version.getReviewedAt()
            );
        }

        notificationWriter.write(
                instructor,
                NotificationType.COURSE_APPROVED,
                isUpdateVersion ? "Course Update Approved" : "Course Approved & Published",
                isUpdateVersion
                        ? "Version " + version.getVersionNumber() + " of '" + version.getName() + "' has been approved and is now live."
                        : "Your course '" + version.getName() + "' has been approved and published on SkillCraft.",
                "COURSE",
                course.getId(),
                version.getReviewedAt()
        );

        eventPublisher.publishEvent(new AuthEmailEvent(
                instructor.getEmail(),
                isUpdateVersion
                        ? "SkillCraft — Course Update Approved: " + version.getName()
                        : "SkillCraft — Course Approved: " + version.getName(),
                "Hello " + instructor.getDisplayName() + ",\n\n"
                        + (isUpdateVersion
                        ? "Version " + version.getVersionNumber() + " of your course '" + version.getName()
                                + "' has been approved and is now live for learners."
                        : "Congratulations! Your course '" + version.getName()
                                + "' has been approved and published on SkillCraft.")
        ));

        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse rejectSubmission(Long versionId, Long adminUserId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw DomainExceptions.badRequest("REJECTION_REASON_REQUIRED", "A rejection reason is required.");
        }

        Instant now = Instant.now();
        CourseVersion version = courseVersionRepository.findDetailedById(versionId)
                .orElseThrow(() -> DomainExceptions.notFound("COURSE_VERSION_NOT_FOUND", "Course submission not found."));

        if (version.getApprovalStatus() != CourseVersionApprovalStatus.PENDING) {
            throw DomainExceptions.conflict(
                    "SUBMISSION_NOT_PENDING",
                    "Only PENDING course submissions can be rejected."
            );
        }

        User admin = userRepository.findById(adminUserId)
                .orElseThrow(() -> DomainExceptions.notFound("ADMIN_NOT_FOUND", "Administrator account not found."));

        String trimmedReason = reason.trim();
        version.reject(admin, trimmedReason, now);
        version.getCourse().touch(version.getReviewedAt());
        courseVersionRepository.save(version);

        User instructor = version.getCourse().getInstructor();
        notificationWriter.write(
                instructor,
                NotificationType.COURSE_REJECTED,
                "Course Submission Rejected",
                "Your submission for '" + version.getName() + "' (v" + version.getVersionNumber()
                        + ") was rejected. Reason: " + trimmedReason,
                "COURSE",
                version.getCourse().getId(),
                version.getReviewedAt()
        );

        eventPublisher.publishEvent(new AuthEmailEvent(
                instructor.getEmail(),
                "SkillCraft — Course Submission Decision: " + version.getName(),
                "Hello " + instructor.getDisplayName() + ",\n\n"
                        + "Your course submission '" + version.getName() + "' (v" + version.getVersionNumber()
                        + ") was not approved at this time.\n"
                        + "Reason: " + trimmedReason + "\n\n"
                        + "You may edit your submission and resubmit it for review."
        ));

        return snapshotService.toDetailResponse(version);
    }
}
