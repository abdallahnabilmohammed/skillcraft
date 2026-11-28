package com.skillcraft.enrollment;

import com.skillcraft.common.PageResponse;
import com.skillcraft.course.Course;
import com.skillcraft.course.CoursePublicationStatus;
import com.skillcraft.course.CourseRepository;
import com.skillcraft.course.CourseVersion;
import com.skillcraft.course.CourseVersionRepository;
import com.skillcraft.enrollment.dto.EnrollmentHistoryItemResponse;
import com.skillcraft.enrollment.dto.InstructorCourseStudentSummary;
import com.skillcraft.enrollment.dto.InstructorEnrollmentRequestSummary;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.notification.NotificationType;
import com.skillcraft.notification.NotificationWriter;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InstructorEnrollmentService {

    private static final List<EnrollmentStatus> ROSTER_STATUSES = List.of(
            EnrollmentStatus.NOT_STARTED,
            EnrollmentStatus.IN_PROGRESS,
            EnrollmentStatus.COMPLETED
    );

    private final EnrollmentRepository enrollmentRepository;
    private final EnrollmentRequestHistoryRepository historyRepository;
    private final CourseRepository courseRepository;
    private final CourseVersionRepository courseVersionRepository;
    private final UserRepository userRepository;
    private final NotificationWriter notificationWriter;

    public InstructorEnrollmentService(
            EnrollmentRepository enrollmentRepository,
            EnrollmentRequestHistoryRepository historyRepository,
            CourseRepository courseRepository,
            CourseVersionRepository courseVersionRepository,
            UserRepository userRepository,
            NotificationWriter notificationWriter
    ) {
        this.enrollmentRepository = enrollmentRepository;
        this.historyRepository = historyRepository;
        this.courseRepository = courseRepository;
        this.courseVersionRepository = courseVersionRepository;
        this.userRepository = userRepository;
        this.notificationWriter = notificationWriter;
    }

    /**
     * FR-INST-02: List pending enrollment requests across instructor's courses (or for a single course).
     */
    @Transactional(readOnly = true)
    public PageResponse<InstructorEnrollmentRequestSummary> listPendingRequests(
            Long instructorId,
            Long courseId,
            Pageable pageable
    ) {
        if (courseId != null) {
            requireOwnedCourse(courseId, instructorId);
        }

        Page<Enrollment> page = enrollmentRepository.findInstructorPendingRequests(instructorId, courseId, pageable);
        List<Enrollment> content = page.getContent();
        if (content.isEmpty()) {
            return PageResponse.from(page.map(e -> null));
        }

        Set<Long> versionIds = content.stream()
                .map(e -> e.getCourse().getCurrentPublishedVersionId())
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<Long, CourseVersion> versionsById = new HashMap<>();
        if (!versionIds.isEmpty()) {
            for (CourseVersion cv : courseVersionRepository.findByIdIn(versionIds)) {
                versionsById.put(cv.getId(), cv);
            }
        }

        Page<InstructorEnrollmentRequestSummary> mapped = page.map(e -> {
            CourseVersion cv = versionsById.get(e.getCourse().getCurrentPublishedVersionId());
            return new InstructorEnrollmentRequestSummary(
                    e.getId(),
                    e.getCourse().getId(),
                    cv != null ? cv.getName() : "",
                    e.getStudent().getId(),
                    e.getStudent().getDisplayName(),
                    e.getStudent().getEmail(),
                    e.getStatus(),
                    e.isHasStarted(),
                    e.getCurrentCourseXp(),
                    e.getProgressPercentage(),
                    e.getUpdatedAt()
            );
        });
        return PageResponse.from(mapped);
    }

    /**
     * FR-ENR-03 & FR-ENR-08: Approve a PENDING enrollment request.
     * - New student (hasStarted=false) -> NOT_STARTED
     * - Returning student (hasStarted=true) -> restores IN_PROGRESS with recalculated progress
     *   against current published version's totalRequiredLessonXp
     */
    @Transactional
    public void approveEnrollmentRequest(Long instructorId, Long enrollmentId) {
        Instant now = Instant.now();
        Enrollment enrollment = enrollmentRepository.findDetailedById(enrollmentId)
                .orElseThrow(() -> DomainExceptions.notFound("ENROLLMENT_NOT_FOUND", "Enrollment request not found."));

        Course course = enrollment.getCourse();
        if (!course.getInstructor().getId().equals(instructorId)) {
            throw DomainExceptions.forbidden("COURSE_OWNERSHIP_REQUIRED", "You do not own the course for this enrollment request.");
        }
        if (enrollment.getStatus() != EnrollmentStatus.PENDING) {
            throw DomainExceptions.conflict("ENROLLMENT_NOT_PENDING", "Only pending enrollment requests can be approved.");
        }
        if (course.getPublicationStatus() != CoursePublicationStatus.PUBLISHED
                || course.getCurrentPublishedVersionId() == null) {
            throw DomainExceptions.conflict(
                    "COURSE_NOT_PUBLISHED",
                    "Cannot approve an enrollment request for an unpublished course."
            );
        }

        CourseVersion liveVersion = courseVersionRepository.findDetailedById(course.getCurrentPublishedVersionId())
                .orElseThrow(() -> DomainExceptions.notFound("PUBLISHED_VERSION_NOT_FOUND", "Current published version not found."));
        User instructor = userRepository.findById(instructorId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "Instructor account not found."));

        boolean returningStudent = enrollment.isHasStarted();
        if (returningStudent) {
            enrollment.approveAndRestoreInProgress(liveVersion.getTotalRequiredLessonXp(), now);
        } else {
            enrollment.approveInitial(now);
        }
        enrollmentRepository.save(enrollment);

        historyRepository.save(new EnrollmentRequestHistory(
                enrollment,
                EnrollmentHistoryEventType.APPROVED,
                instructor,
                returningStudent ? "Re-enrollment approved; prior progress restored." : null,
                now
        ));

        // FR-NOTIF-02: Notify student of enrollment approval
        notificationWriter.write(
                enrollment.getStudent(),
                NotificationType.ENROLLMENT_APPROVED,
                "Enrollment Request Approved",
                returningStudent
                        ? "Your re-enrollment in '" + liveVersion.getName() + "' has been approved. Your previous progress has been restored."
                        : "Your enrollment request for '" + liveVersion.getName() + "' has been approved! Click Start Adventure to begin.",
                "ENROLLMENT",
                enrollment.getId(),
                now
        );
    }

    /**
     * FR-ENR-03: Reject a PENDING enrollment request.
     */
    @Transactional
    public void rejectEnrollmentRequest(Long instructorId, Long enrollmentId, String notes) {
        Instant now = Instant.now();
        Enrollment enrollment = enrollmentRepository.findDetailedById(enrollmentId)
                .orElseThrow(() -> DomainExceptions.notFound("ENROLLMENT_NOT_FOUND", "Enrollment request not found."));

        Course course = enrollment.getCourse();
        if (!course.getInstructor().getId().equals(instructorId)) {
            throw DomainExceptions.forbidden("COURSE_OWNERSHIP_REQUIRED", "You do not own the course for this enrollment request.");
        }
        if (enrollment.getStatus() != EnrollmentStatus.PENDING) {
            throw DomainExceptions.conflict("ENROLLMENT_NOT_PENDING", "Only pending enrollment requests can be rejected.");
        }

        User instructor = userRepository.findById(instructorId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "Instructor account not found."));
        String courseName = course.getCurrentPublishedVersionId() != null
                ? courseVersionRepository.findById(course.getCurrentPublishedVersionId())
                        .map(CourseVersion::getName)
                        .orElse("this course")
                : "this course";

        enrollment.rejectPending(now);
        enrollmentRepository.save(enrollment);

        String trimmedNotes = (notes == null || notes.isBlank()) ? null : notes.trim();
        historyRepository.save(new EnrollmentRequestHistory(
                enrollment,
                EnrollmentHistoryEventType.REJECTED_BY_INSTRUCTOR,
                instructor,
                trimmedNotes,
                now
        ));

        // FR-NOTIF-02: Notify student of enrollment rejection
        String message = trimmedNotes != null
                ? "Your enrollment request for '" + courseName + "' was declined. Note: " + trimmedNotes
                : "Your enrollment request for '" + courseName + "' was declined by the instructor.";
        notificationWriter.write(
                enrollment.getStudent(),
                NotificationType.ENROLLMENT_REJECTED,
                "Enrollment Request Declined",
                message,
                "ENROLLMENT",
                enrollment.getId(),
                now
        );
    }

    /**
     * FR-INST-03: List enrolled students for an instructor's course.
     */
    @Transactional(readOnly = true)
    public PageResponse<InstructorCourseStudentSummary> listCourseStudents(
            Long instructorId,
            Long courseId,
            EnrollmentStatus statusFilter,
            Pageable pageable
    ) {
        requireOwnedCourse(courseId, instructorId);

        List<EnrollmentStatus> statuses;
        if (statusFilter != null) {
            if (!ROSTER_STATUSES.contains(statusFilter)) {
                throw DomainExceptions.badRequest(
                        "INVALID_ROSTER_STATUS",
                        "Status filter must be one of NOT_STARTED, IN_PROGRESS, or COMPLETED."
                );
            }
            statuses = List.of(statusFilter);
        } else {
            statuses = ROSTER_STATUSES;
        }

        Page<InstructorCourseStudentSummary> page = enrollmentRepository
                .findInstructorCourseStudents(courseId, instructorId, statuses, pageable)
                .map(e -> new InstructorCourseStudentSummary(
                        e.getId(),
                        e.getStudent().getId(),
                        e.getStudent().getDisplayName(),
                        e.getStudent().getEmail(),
                        e.getStatus(),
                        e.isHasStarted(),
                        e.getActiveCycleNumber(),
                        e.getCurrentCourseXp(),
                        e.getProgressPercentage(),
                        e.isFinalBossUnlocked(),
                        e.isGradesLocked(),
                        e.getStartedAt(),
                        e.getCompletedAt(),
                        e.getCompletedCourseXp()
                ));
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public List<EnrollmentHistoryItemResponse> getEnrollmentHistory(Long instructorId, Long enrollmentId) {
        Enrollment enrollment = enrollmentRepository.findDetailedById(enrollmentId)
                .orElseThrow(() -> DomainExceptions.notFound("ENROLLMENT_NOT_FOUND", "Enrollment not found."));
        if (!enrollment.getCourse().getInstructor().getId().equals(instructorId)) {
            throw DomainExceptions.forbidden("COURSE_OWNERSHIP_REQUIRED", "You do not own this course.");
        }
        return historyRepository.findByEnrollmentIdOrderByCreatedAtDesc(enrollmentId).stream()
                .map(h -> new EnrollmentHistoryItemResponse(
                        h.getId(),
                        h.getEventType(),
                        h.getActorUser() != null ? h.getActorUser().getId() : null,
                        h.getActorUser() != null ? h.getActorUser().getDisplayName() : null,
                        h.getNotes(),
                        h.getCreatedAt()
                ))
                .toList();
    }

    private Course requireOwnedCourse(Long courseId, Long instructorId) {
        Course course = courseRepository.findWithInstructorById(courseId)
                .orElseThrow(() -> DomainExceptions.notFound("COURSE_NOT_FOUND", "Course not found."));
        if (!course.getInstructor().getId().equals(instructorId)) {
            throw DomainExceptions.forbidden("COURSE_OWNERSHIP_REQUIRED", "You do not own this course.");
        }
        return course;
    }
}
