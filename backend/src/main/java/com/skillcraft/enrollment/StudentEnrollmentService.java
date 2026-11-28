package com.skillcraft.enrollment;

import com.skillcraft.common.PageResponse;
import com.skillcraft.course.Course;
import com.skillcraft.course.CourseVersion;
import com.skillcraft.course.CourseVersionRepository;
import com.skillcraft.enrollment.dto.StudentEnrollmentResponse;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.notification.NotificationType;
import com.skillcraft.notification.NotificationWriter;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentEnrollmentService {

    private static final List<EnrollmentStatus> ACTIVE_ADVENTURE_STATUSES = List.of(
            EnrollmentStatus.NOT_STARTED,
            EnrollmentStatus.IN_PROGRESS
    );

    private static final List<EnrollmentStatus> REQUEST_FEED_STATUSES = List.of(
            EnrollmentStatus.PENDING,
            EnrollmentStatus.REJECTED,
            EnrollmentStatus.CANCELLED,
            EnrollmentStatus.UNENROLLED
    );

    private final EnrollmentRepository enrollmentRepository;
    private final EnrollmentRequestHistoryRepository historyRepository;
    private final EnrollmentCycleRepository cycleRepository;
    private final CourseVersionRepository courseVersionRepository;
    private final UserRepository userRepository;
    private final NotificationWriter notificationWriter;

    public StudentEnrollmentService(
            EnrollmentRepository enrollmentRepository,
            EnrollmentRequestHistoryRepository historyRepository,
            EnrollmentCycleRepository cycleRepository,
            CourseVersionRepository courseVersionRepository,
            UserRepository userRepository,
            NotificationWriter notificationWriter
    ) {
        this.enrollmentRepository = enrollmentRepository;
        this.historyRepository = historyRepository;
        this.cycleRepository = cycleRepository;
        this.courseVersionRepository = courseVersionRepository;
        this.userRepository = userRepository;
        this.notificationWriter = notificationWriter;
    }

    /**
     * FR-ENR-01 & FR-ENR-08: Submit an enrollment request (or re-request after REJECTED/CANCELLED/UNENROLLED)
     * for a currently PUBLISHED course of an ACTIVE instructor.
     */
    @Transactional
    public StudentEnrollmentResponse requestEnrollment(Long studentId, Long courseId) {
        Instant now = Instant.now();
        CourseVersion publishedVersion = courseVersionRepository.findPublishedDetailByCourseId(courseId)
                .orElseThrow(() -> DomainExceptions.notFound(
                        "COURSE_NOT_AVAILABLE",
                        "Published course not found or is not accepting enrollments."
                ));

        Course course = publishedVersion.getCourse();
        User student = userRepository.findById(studentId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "Student account not found."));

        Optional<Enrollment> existingOpt = enrollmentRepository.findDetailedByStudentIdAndCourseId(studentId, courseId);
        Enrollment enrollment;

        if (existingOpt.isEmpty()) {
            enrollment = enrollmentRepository.save(new Enrollment(student, course, now));
        } else {
            enrollment = existingOpt.get();
            switch (enrollment.getStatus()) {
                case PENDING -> throw DomainExceptions.conflict(
                        "ENROLLMENT_ALREADY_PENDING",
                        "You already have a pending enrollment request for this course."
                );
                case NOT_STARTED, IN_PROGRESS -> throw DomainExceptions.conflict(
                        "ALREADY_ENROLLED",
                        "You are already enrolled in this course."
                );
                case COMPLETED -> throw DomainExceptions.conflict(
                        "COURSE_ALREADY_COMPLETED",
                        "You have already completed this course."
                );
                case REJECTED, CANCELLED, UNENROLLED -> {
                    enrollment.markPendingRequest(now);
                    enrollment = enrollmentRepository.save(enrollment);
                }
            }
        }

        historyRepository.save(new EnrollmentRequestHistory(
                enrollment,
                EnrollmentHistoryEventType.REQUESTED,
                student,
                enrollment.isHasStarted() ? "Re-enrollment requested by returning student." : null,
                now
        ));

        // FR-NOTIF-01: Notify course instructor of new enrollment request
        notificationWriter.write(
                course.getInstructor(),
                NotificationType.ENROLLMENT_REQUESTED,
                "New Enrollment Request",
                student.getDisplayName() + " requested to enroll in '" + publishedVersion.getName() + "'.",
                "ENROLLMENT",
                enrollment.getId(),
                now
        );

        return toResponse(enrollment, publishedVersion);
    }

    /**
     * FR-ENR-02: Cancel a PENDING enrollment request.
     */
    @Transactional
    public StudentEnrollmentResponse cancelPendingRequest(Long studentId, Long courseId) {
        Instant now = Instant.now();
        Enrollment enrollment = enrollmentRepository.findDetailedByStudentIdAndCourseId(studentId, courseId)
                .orElseThrow(() -> DomainExceptions.notFound("ENROLLMENT_NOT_FOUND", "Enrollment record not found."));

        if (enrollment.getStatus() != EnrollmentStatus.PENDING) {
            throw DomainExceptions.conflict(
                    "ENROLLMENT_NOT_PENDING",
                    "Only pending enrollment requests can be cancelled."
            );
        }

        enrollment.cancelPending(now);
        enrollment = enrollmentRepository.save(enrollment);

        historyRepository.save(new EnrollmentRequestHistory(
                enrollment,
                EnrollmentHistoryEventType.CANCELLED_BY_STUDENT,
                enrollment.getStudent(),
                null,
                now
        ));

        CourseVersion displayVersion = resolveDisplayVersion(enrollment);
        return toResponse(enrollment, displayVersion);
    }

    /**
     * FR-ENR-06 & Rev 3 Decision 5: Start Adventure.
     * Creates Cycle 1 in enrollment_cycles BEFORE updating enrollments.active_cycle_number = 1.
     * Allowed even if course was later unpublished (enrolled students retain full access).
     */
    @Transactional
    public StudentEnrollmentResponse startAdventure(Long studentId, Long courseId) {
        Instant now = Instant.now();
        Enrollment enrollment = enrollmentRepository.findDetailedByStudentIdAndCourseId(studentId, courseId)
                .orElseThrow(() -> DomainExceptions.notFound("ENROLLMENT_NOT_FOUND", "Enrollment record not found."));

        if (enrollment.getStatus() == EnrollmentStatus.IN_PROGRESS && enrollment.isHasStarted()) {
            return toResponse(enrollment, resolveDisplayVersion(enrollment));
        }

        if (enrollment.getStatus() != EnrollmentStatus.NOT_STARTED || enrollment.isHasStarted()) {
            throw DomainExceptions.conflict(
                    "ADVENTURE_NOT_STARTABLE",
                    "Only approved enrollments in NOT_STARTED status can start the adventure."
            );
        }

        // Insert & flush Cycle 1 first to satisfy FK_enrollments_active_cycle (id, active_cycle_number)
        cycleRepository.saveAndFlush(new EnrollmentCycle(enrollment, 1, now));

        enrollment.startAdventure(1, now);
        enrollment = enrollmentRepository.saveAndFlush(enrollment);

        return toResponse(enrollment, resolveDisplayVersion(enrollment));
    }

    /**
     * FR-ENR-07 & P3-C3: Unenroll from NOT_STARTED or IN_PROGRESS (preserves prior progress/XP/cycle).
     * Permanently blocked for COMPLETED enrollments.
     */
    @Transactional
    public StudentEnrollmentResponse unenroll(Long studentId, Long courseId) {
        Instant now = Instant.now();
        Enrollment enrollment = enrollmentRepository.findDetailedByStudentIdAndCourseId(studentId, courseId)
                .orElseThrow(() -> DomainExceptions.notFound("ENROLLMENT_NOT_FOUND", "Enrollment record not found."));

        if (enrollment.getStatus() == EnrollmentStatus.COMPLETED) {
            throw DomainExceptions.conflict(
                    "ENROLLMENT_COMPLETED_TERMINAL",
                    "Completed courses are permanently recorded and cannot be unenrolled."
            );
        }
        if (enrollment.getStatus() != EnrollmentStatus.NOT_STARTED
                && enrollment.getStatus() != EnrollmentStatus.IN_PROGRESS) {
            throw DomainExceptions.conflict(
                    "ENROLLMENT_NOT_ACTIVE",
                    "You are not currently enrolled in this course."
            );
        }

        enrollment.unenroll(now);
        enrollment = enrollmentRepository.save(enrollment);

        historyRepository.save(new EnrollmentRequestHistory(
                enrollment,
                EnrollmentHistoryEventType.UNENROLLED,
                enrollment.getStudent(),
                null,
                now
        ));

        return toResponse(enrollment, resolveDisplayVersion(enrollment));
    }

    @Transactional(readOnly = true)
    public StudentEnrollmentResponse getEnrollmentForCourse(Long studentId, Long courseId) {
        Enrollment enrollment = enrollmentRepository.findDetailedByStudentIdAndCourseId(studentId, courseId)
                .orElseThrow(() -> DomainExceptions.notFound("ENROLLMENT_NOT_FOUND", "No enrollment record found for this course."));
        return toResponse(enrollment, resolveDisplayVersion(enrollment));
    }

    /**
     * FR-LIST-01..02: My Adventures (NOT_STARTED + IN_PROGRESS) sorted alphabetically A-Z by course title.
     */
    @Transactional(readOnly = true)
    public PageResponse<StudentEnrollmentResponse> listMyAdventures(Long studentId, Pageable pageable) {
        Page<Enrollment> page = enrollmentRepository.findStudentAdventuresAlphabetical(
                studentId,
                ACTIVE_ADVENTURE_STATUSES,
                pageable
        );
        return PageResponse.from(mapPageWithVersions(page));
    }

    @Transactional(readOnly = true)
    public PageResponse<StudentEnrollmentResponse> listMyEnrollmentRequests(Long studentId, Pageable pageable) {
        Page<Enrollment> page = enrollmentRepository.findByStudentIdAndStatusInOrderByUpdatedAtDesc(
                studentId,
                REQUEST_FEED_STATUSES,
                pageable
        );
        return PageResponse.from(mapPageWithVersions(page));
    }

    /**
     * FR-LIST-03..04: Completed Adventures sorted by most recently completed first.
     */
    @Transactional(readOnly = true)
    public PageResponse<StudentEnrollmentResponse> listCompletedAdventures(Long studentId, Pageable pageable) {
        Page<Enrollment> page = enrollmentRepository.findByStudentIdAndStatusOrderByCompletedAtDesc(
                studentId,
                EnrollmentStatus.COMPLETED,
                pageable
        );
        return PageResponse.from(mapPageWithVersions(page));
    }

    private Page<StudentEnrollmentResponse> mapPageWithVersions(Page<Enrollment> page) {
        List<Enrollment> content = page.getContent();
        if (content.isEmpty()) {
            return page.map(e -> null);
        }

        Set<Long> versionIds = content.stream()
                .map(StudentEnrollmentService::displayVersionIdFor)
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        Map<Long, CourseVersion> versionsById = new HashMap<>();
        if (!versionIds.isEmpty()) {
            for (CourseVersion cv : courseVersionRepository.findByIdIn(versionIds)) {
                versionsById.put(cv.getId(), cv);
            }
        }

        return page.map(e -> toResponse(e, versionsById.get(displayVersionIdFor(e))));
    }

    private CourseVersion resolveDisplayVersion(Enrollment enrollment) {
        Long versionId = displayVersionIdFor(enrollment);
        if (versionId == null) {
            return null;
        }
        return courseVersionRepository.findDetailedById(versionId).orElse(null);
    }

    private static Long displayVersionIdFor(Enrollment enrollment) {
        if (enrollment.getStatus() == EnrollmentStatus.COMPLETED && enrollment.getCompletedCourseVersionId() != null) {
            return enrollment.getCompletedCourseVersionId();
        }
        return enrollment.getCourse().getCurrentPublishedVersionId();
    }

    private static StudentEnrollmentResponse toResponse(Enrollment e, CourseVersion version) {
        Course course = e.getCourse();
        String courseImageUrl = (version != null && version.getCourseImageMedia() != null)
                ? "/api/v1/media/files/" + version.getCourseImageMedia().getPublicId()
                : null;
        return new StudentEnrollmentResponse(
                e.getId(),
                course.getId(),
                version != null ? version.getName() : "",
                version != null ? version.getCategory().getName() : "",
                version != null ? Byte.toUnsignedInt(version.getDifficultyLevel()) : 1,
                courseImageUrl,
                course.getPublicationStatus(),
                course.getInstructor().getId(),
                course.getInstructor().getDisplayName(),
                e.getStatus(),
                e.isHasStarted(),
                e.getActiveCycleNumber(),
                e.getCurrentCourseXp(),
                version != null ? version.getTotalRequiredLessonXp() : 0,
                e.getProgressPercentage(),
                e.isFinalBossUnlocked(),
                e.isGradesLocked(),
                e.getStartedAt(),
                e.getCompletedAt(),
                e.getCompletedCourseXp(),
                e.getUpdatedAt()
        );
    }
}
