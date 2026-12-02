package com.skillcraft.gradebook;

import com.skillcraft.course.AssessmentType;
import com.skillcraft.course.CourseVersion;
import com.skillcraft.course.CourseVersionRepository;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentCycle;
import com.skillcraft.enrollment.EnrollmentCycleRepository;
import com.skillcraft.enrollment.EnrollmentCycleStatus;
import com.skillcraft.enrollment.EnrollmentRepository;
import com.skillcraft.enrollment.EnrollmentStatus;
import com.skillcraft.exam.FinalBossExamService;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.gradebook.dto.EditGradeRequest;
import com.skillcraft.gradebook.dto.GradeAuditLogResponse;
import com.skillcraft.gradebook.dto.InstructorAttemptGradeItem;
import com.skillcraft.gradebook.dto.StudentGradebookResponse;
import com.skillcraft.learning.AssessmentAttempt;
import com.skillcraft.learning.AssessmentAttemptRepository;
import com.skillcraft.learning.AttemptStatus;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import com.skillcraft.xp.ProgressionRecalculationService;
import com.skillcraft.xp.XpActivityType;
import com.skillcraft.xp.XpEventReason;
import com.skillcraft.xp.XpLedgerService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Instructor gradebook and audited grade-override governance (FR-INST-04..05, D3, P3-C2, P3-C3).
 */
@Service
public class InstructorGradebookService {

    private final EnrollmentRepository enrollmentRepository;
    private final EnrollmentCycleRepository cycleRepository;
    private final CourseVersionRepository courseVersionRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final GradeAuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final XpLedgerService xpLedgerService;
    private final ProgressionRecalculationService progressionService;
    private final FinalBossExamService finalBossExamService;

    public InstructorGradebookService(
            EnrollmentRepository enrollmentRepository,
            EnrollmentCycleRepository cycleRepository,
            CourseVersionRepository courseVersionRepository,
            AssessmentAttemptRepository attemptRepository,
            GradeAuditLogRepository auditLogRepository,
            UserRepository userRepository,
            XpLedgerService xpLedgerService,
            ProgressionRecalculationService progressionService,
            FinalBossExamService finalBossExamService
    ) {
        this.enrollmentRepository = enrollmentRepository;
        this.cycleRepository = cycleRepository;
        this.courseVersionRepository = courseVersionRepository;
        this.attemptRepository = attemptRepository;
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.xpLedgerService = xpLedgerService;
        this.progressionService = progressionService;
        this.finalBossExamService = finalBossExamService;
    }

    @Transactional(readOnly = true)
    public StudentGradebookResponse getStudentGradebook(Long instructorId, Long courseId, Long enrollmentId) {
        Enrollment enrollment = enrollmentRepository.findDetailedById(enrollmentId)
                .orElseThrow(() -> DomainExceptions.notFound("ENROLLMENT_NOT_FOUND", "Enrollment not found."));

        if (!enrollment.getCourse().getId().equals(courseId)
                || !enrollment.getCourse().getInstructor().getId().equals(instructorId)) {
            throw DomainExceptions.forbidden("COURSE_OWNERSHIP_REQUIRED", "You do not own the course for this enrollment.");
        }

        List<InstructorAttemptGradeItem> attempts = List.of();
        if (enrollment.getActiveCycleNumber() != null) {
            EnrollmentCycle cycle = cycleRepository
                    .findByEnrollmentIdAndCycleNumber(enrollment.getId(), enrollment.getActiveCycleNumber())
                    .orElse(null);
            if (cycle != null) {
                boolean cycleActive = cycle.getStatus() == EnrollmentCycleStatus.ACTIVE;
                attempts = attemptRepository
                        .findByEnrollmentCycleIdAndStatus(cycle.getId(), AttemptStatus.SUBMITTED)
                        .stream()
                        .sorted(Comparator.comparing(AssessmentAttempt::getSubmittedAt).reversed())
                        .map(a -> new InstructorAttemptGradeItem(
                                a.getId(),
                                a.getAssessmentType(),
                                a.getLessonKey(),
                                a.getModelSlot() != null ? Byte.toUnsignedInt(a.getModelSlot()) : null,
                                a.getAttemptNumber(),
                                a.isReviewPractice(),
                                a.getTotalQuestions(),
                                a.getAutoCorrectCount(),
                                a.getEffectiveCorrectCount(),
                                a.getEffectiveScorePercentage(),
                                Boolean.TRUE.equals(a.getPassed()),
                                a.isGradeOverridden(),
                                cycleActive
                                        && enrollment.getStatus() == EnrollmentStatus.IN_PROGRESS
                                        && !enrollment.isGradesLocked()
                                        && !a.isReviewPractice(),
                                a.getSubmittedAt()
                        ))
                        .toList();
            }
        }

        List<GradeAuditLogResponse> auditLogs = auditLogRepository
                .findByEnrollmentIdOrderByCreatedAtDesc(enrollment.getId())
                .stream()
                .map(log -> new GradeAuditLogResponse(
                        log.getId(),
                        log.getAttempt().getId(),
                        log.getActorUser().getId(),
                        log.getActorUser().getDisplayName(),
                        log.getOldCorrectCount(),
                        log.getNewCorrectCount(),
                        log.getOldScorePercentage(),
                        log.getNewScorePercentage(),
                        log.isOldPassed(),
                        log.isNewPassed(),
                        log.getReason(),
                        log.getCreatedAt()
                ))
                .toList();

        return new StudentGradebookResponse(
                enrollment.getId(),
                enrollment.getCourse().getId(),
                enrollment.getStudent().getId(),
                enrollment.getStudent().getDisplayName(),
                enrollment.getStudent().getEmail(),
                enrollment.getStatus(),
                enrollment.getActiveCycleNumber(),
                enrollment.getCurrentCourseXp(),
                enrollment.getProgressPercentage(),
                enrollment.isFinalBossUnlocked(),
                enrollment.isGradesLocked(),
                enrollment.getStartedAt(),
                enrollment.getCompletedAt(),
                attempts,
                auditLogs
        );
    }

    /**
     * FR-INST-04..05 & D3: Edits a submitted graded attempt for an IN_PROGRESS student, writes an
     * immutable grade_audit_logs entry, and applies cascading XP deduction/suspension/restoration.
     */
    @Transactional
    public StudentGradebookResponse editAttemptGrade(Long instructorId, Long attemptId, EditGradeRequest request) {
        Instant now = Instant.now();
        AssessmentAttempt attempt = attemptRepository.findDetailedById(attemptId)
                .orElseThrow(() -> DomainExceptions.notFound("ATTEMPT_NOT_FOUND", "Assessment attempt not found."));

        Enrollment enrollment = attempt.getEnrollment();
        if (!enrollment.getCourse().getInstructor().getId().equals(instructorId)) {
            throw DomainExceptions.forbidden("COURSE_OWNERSHIP_REQUIRED", "You do not own the course for this attempt.");
        }
        if (attempt.getStatus() != AttemptStatus.SUBMITTED) {
            throw DomainExceptions.conflict("ATTEMPT_NOT_SUBMITTED", "Only submitted assessment attempts can be graded.");
        }
        if (attempt.isReviewPractice()) {
            throw DomainExceptions.conflict(
                    "REVIEW_PRACTICE_NOT_EDITABLE",
                    "Review practice attempts cannot be edited or promoted to graded attempts."
            );
        }
        if (enrollment.isGradesLocked() || enrollment.getStatus() == EnrollmentStatus.COMPLETED) {
            throw DomainExceptions.conflict(
                    "GRADES_LOCKED_POST_COMPLETION",
                    "Grades are permanently locked once a student completes a course."
            );
        }
        if (enrollment.getStatus() != EnrollmentStatus.IN_PROGRESS) {
            throw DomainExceptions.conflict(
                    "ENROLLMENT_NOT_IN_PROGRESS",
                    "Grades can only be edited while the student's enrollment is in progress."
            );
        }

        EnrollmentCycle cycle = attempt.getEnrollmentCycle();
        if (cycle.getStatus() != EnrollmentCycleStatus.ACTIVE) {
            throw DomainExceptions.conflict(
                    "INACTIVE_CYCLE_NOT_EDITABLE",
                    "Attempts from a closed or reset learning cycle cannot be edited."
            );
        }

        int newCorrect = request.newCorrectCount();
        if (newCorrect < 0 || newCorrect > attempt.getTotalQuestions()) {
            throw DomainExceptions.badRequest(
                    "INVALID_GRADE_VALUE",
                    "Grade must be between 0 and " + attempt.getTotalQuestions() + "."
            );
        }

        int oldCorrect = attempt.getEffectiveCorrectCount();
        if (newCorrect == oldCorrect) {
            throw DomainExceptions.badRequest("GRADE_UNCHANGED", "New grade is identical to the current grade.");
        }

        BigDecimal oldScorePct = attempt.getEffectiveScorePercentage();
        boolean oldPassed = Boolean.TRUE.equals(attempt.getPassed());

        // Predict new pass state before saving to guard UX_attempts_one_graded_pass_per_lesson_cycle
        BigDecimal newScorePct = AssessmentAttempt.computePercentage(newCorrect, attempt.getTotalQuestions());
        boolean newPassed = (attempt.getAssessmentType() == AssessmentType.FINAL_BOSS_MODEL)
                ? newScorePct.compareTo(attempt.getPassingPercentageSnapshot()) >= 0
                : newCorrect >= attempt.getPassingCorrectCountSnapshot();

        if (!oldPassed && newPassed && attempt.getAssessmentType() != AssessmentType.FINAL_BOSS_MODEL) {
            boolean anotherPassingExists = attemptRepository
                    .existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                            cycle.getId(), attempt.getAssessmentType(), attempt.getLessonKey()
                    );
            if (anotherPassingExists) {
                throw DomainExceptions.conflict(
                        "ALREADY_HAS_PASSING_ATTEMPT",
                        "Another passing graded attempt already exists for this lesson assessment in the active cycle."
                );
            }
        }

        User instructor = userRepository.findById(instructorId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "Instructor account not found."));

        attempt.applyInstructorGradeOverride(newCorrect);
        attempt = attemptRepository.saveAndFlush(attempt);

        GradeAuditLog auditLog = auditLogRepository.saveAndFlush(new GradeAuditLog(
                attempt,
                enrollment,
                instructor,
                oldCorrect,
                newCorrect,
                oldScorePct,
                attempt.getEffectiveScorePercentage(),
                oldPassed,
                newPassed,
                request.reason(),
                now
        ));

        // Apply D3 XP & progression governance when pass/fail outcome flips
        if (oldPassed != newPassed) {
            applyPassStateFlipGovernance(attempt, enrollment, cycle, auditLog, oldPassed, newPassed, now);
        }

        return getStudentGradebook(instructorId, enrollment.getCourse().getId(), enrollment.getId());
    }

    private void applyPassStateFlipGovernance(
            AssessmentAttempt attempt,
            Enrollment enrollment,
            EnrollmentCycle cycle,
            GradeAuditLog auditLog,
            boolean oldPassed,
            boolean newPassed,
            Instant now
    ) {
        CourseVersion liveVersion = courseVersionRepository
                .findDetailedById(enrollment.getCourse().getCurrentPublishedVersionId())
                .orElseThrow(() -> DomainExceptions.notFound("COURSE_VERSION_NOT_FOUND", "Current published version not found."));
        UUID lessonKey = attempt.getLessonKey();

        switch (attempt.getAssessmentType()) {
            case LESSON_CHECK -> {
                if (oldPassed && !newPassed) {
                    // D3: Lowering Lesson Check below 4/5 deducts 10 XP and suspends dependent Exercise 20 XP
                    xpLedgerService.deductActivityXp(
                            enrollment, cycle, XpActivityType.LESSON_CHECK_PASS, lessonKey,
                            XpEventReason.INSTRUCTOR_GRADE_LOWER_DEDUCT,
                            "grade-lower-check:" + auditLog.getId(),
                            attempt.getId(), auditLog.getId(), now
                    );
                    boolean hasPassingExercise = attemptRepository
                            .existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                                    cycle.getId(), AssessmentType.LESSON_EXERCISE, lessonKey
                            );
                    if (hasPassingExercise) {
                        xpLedgerService.deductActivityXp(
                                enrollment, cycle, XpActivityType.LESSON_EXERCISE_PASS, lessonKey,
                                XpEventReason.PREREQUISITE_LOCK_SUSPEND,
                                "grade-suspend-ex:" + auditLog.getId(),
                                null, auditLog.getId(), now
                        );
                    }
                } else if (!oldPassed && newPassed) {
                    // D3: Raising Lesson Check to pass awards 10 XP and auto-restores suspended Exercise 20 XP
                    xpLedgerService.creditActivityXp(
                            enrollment, cycle, XpActivityType.LESSON_CHECK_PASS, lessonKey,
                            XpEventReason.INSTRUCTOR_GRADE_RAISE,
                            "grade-raise-check:" + auditLog.getId(),
                            attempt.getId(), auditLog.getId(), now
                    );
                    boolean hasPassingExercise = attemptRepository
                            .existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                                    cycle.getId(), AssessmentType.LESSON_EXERCISE, lessonKey
                            );
                    if (hasPassingExercise) {
                        xpLedgerService.creditActivityXp(
                                enrollment, cycle, XpActivityType.LESSON_EXERCISE_PASS, lessonKey,
                                XpEventReason.PREREQUISITE_UNLOCK_RESTORE,
                                "grade-restore-ex:" + auditLog.getId(),
                                null, auditLog.getId(), now
                        );
                    }
                }
                progressionService.recalculateActiveCourseProgress(enrollment, cycle, liveVersion, now);
            }
            case LESSON_EXERCISE -> {
                if (oldPassed && !newPassed) {
                    xpLedgerService.deductActivityXp(
                            enrollment, cycle, XpActivityType.LESSON_EXERCISE_PASS, lessonKey,
                            XpEventReason.INSTRUCTOR_GRADE_LOWER_DEDUCT,
                            "grade-lower-ex:" + auditLog.getId(),
                            attempt.getId(), auditLog.getId(), now
                    );
                } else if (!oldPassed && newPassed) {
                    boolean checkPassed = attemptRepository
                            .existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                                    cycle.getId(), AssessmentType.LESSON_CHECK, lessonKey
                            );
                    if (checkPassed) {
                        xpLedgerService.creditActivityXp(
                                enrollment, cycle, XpActivityType.LESSON_EXERCISE_PASS, lessonKey,
                                XpEventReason.INSTRUCTOR_GRADE_RAISE,
                                "grade-raise-ex:" + auditLog.getId(),
                                attempt.getId(), auditLog.getId(), now
                        );
                    }
                }
                progressionService.recalculateActiveCourseProgress(enrollment, cycle, liveVersion, now);
            }
            case FINAL_BOSS_MODEL -> {
                if (!oldPassed && newPassed) {
                    if (!enrollment.isFinalBossUnlocked()) {
                        throw DomainExceptions.conflict(
                                "FINAL_BOSS_LOCKED",
                                "Cannot finalize course completion via Final Boss grade override while required lesson progress is below 100%."
                        );
                    }
                    finalBossExamService.finalizeCourseCompletion(
                            enrollment,
                            cycle,
                            attempt,
                            XpEventReason.INSTRUCTOR_GRADE_RAISE,
                            "grade-raise-boss:" + auditLog.getId(),
                            auditLog.getId(),
                            now
                    );
                }
            }
        }
    }
}
