package com.skillcraft.exam;

import com.skillcraft.course.Assessment;
import com.skillcraft.course.AssessmentRepository;
import com.skillcraft.course.AssessmentType;
import com.skillcraft.course.CourseVersion;
import com.skillcraft.course.CourseVersionRepository;
import com.skillcraft.course.FinalBossConfig;
import com.skillcraft.course.FinalBossConfigRepository;
import com.skillcraft.course.Question;
import com.skillcraft.course.QuestionOption;
import com.skillcraft.course.QuestionOptionRepository;
import com.skillcraft.course.QuestionRepository;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentCycle;
import com.skillcraft.enrollment.EnrollmentCycleRepository;
import com.skillcraft.enrollment.EnrollmentCycleStatus;
import com.skillcraft.enrollment.EnrollmentRepository;
import com.skillcraft.enrollment.EnrollmentStatus;
import com.skillcraft.exam.dto.FinalBossAttemptView;
import com.skillcraft.exam.dto.FinalBossStatusResponse;
import com.skillcraft.exam.dto.FinalBossSubmissionResult;
import com.skillcraft.exam.dto.IncorrectAnswerReviewItem;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.learning.AssessmentAttempt;
import com.skillcraft.learning.AssessmentAttemptAnswer;
import com.skillcraft.learning.AssessmentAttemptAnswerRepository;
import com.skillcraft.learning.AssessmentAttemptRepository;
import com.skillcraft.learning.AttemptStatus;
import com.skillcraft.learning.dto.AnswerSubmissionInput;
import com.skillcraft.learning.dto.StudentOptionView;
import com.skillcraft.learning.dto.StudentQuestionView;
import com.skillcraft.learning.dto.SubmitAssessmentRequest;
import com.skillcraft.user.StudentProfile;
import com.skillcraft.user.StudentProfileRepository;
import com.skillcraft.xp.XpActivityType;
import com.skillcraft.xp.XpEventReason;
import com.skillcraft.xp.XpLedgerService;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FinalBossExamService {

    private static final int MAX_ATTEMPTS_PER_CYCLE = 3;

    private final EnrollmentRepository enrollmentRepository;
    private final EnrollmentCycleRepository cycleRepository;
    private final CourseVersionRepository courseVersionRepository;
    private final FinalBossConfigRepository finalBossConfigRepository;
    private final AssessmentRepository assessmentRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final AssessmentAttemptAnswerRepository attemptAnswerRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final XpLedgerService xpLedgerService;
    private final SecureRandom secureRandom = new SecureRandom();

    public FinalBossExamService(
            EnrollmentRepository enrollmentRepository,
            EnrollmentCycleRepository cycleRepository,
            CourseVersionRepository courseVersionRepository,
            FinalBossConfigRepository finalBossConfigRepository,
            AssessmentRepository assessmentRepository,
            QuestionRepository questionRepository,
            QuestionOptionRepository questionOptionRepository,
            AssessmentAttemptRepository attemptRepository,
            AssessmentAttemptAnswerRepository attemptAnswerRepository,
            StudentProfileRepository studentProfileRepository,
            XpLedgerService xpLedgerService
    ) {
        this.enrollmentRepository = enrollmentRepository;
        this.cycleRepository = cycleRepository;
        this.courseVersionRepository = courseVersionRepository;
        this.finalBossConfigRepository = finalBossConfigRepository;
        this.assessmentRepository = assessmentRepository;
        this.questionRepository = questionRepository;
        this.questionOptionRepository = questionOptionRepository;
        this.attemptRepository = attemptRepository;
        this.attemptAnswerRepository = attemptAnswerRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.xpLedgerService = xpLedgerService;
    }

    /**
     * FR-EXAM-01 & FR-EXAM-11: Returns student's Final Boss status without exposing failed attempt history.
     */
    @Transactional(readOnly = true)
    public FinalBossStatusResponse getStatus(Long studentId, Long courseId) {
        Enrollment enrollment = requireEnrolledActiveOrCompleted(studentId, courseId);
        CourseVersion version = resolveCourseVersion(enrollment);
        FinalBossConfig config = finalBossConfigRepository.findById(version.getId())
                .orElseThrow(() -> DomainExceptions.notFound("FINAL_BOSS_NOT_FOUND", "Final Boss configuration not found."));

        if (enrollment.getStatus() == EnrollmentStatus.COMPLETED) {
            return new FinalBossStatusResponse(
                    courseId,
                    true,
                    false,
                    enrollment.getActiveCycleNumber(),
                    0,
                    0,
                    config.getQuestionsPerModel(),
                    config.getPassingPercentage(),
                    false,
                    null,
                    enrollment.getCompletedFinalBossAttemptId(),
                    enrollment.getCompletedCourseXp(),
                    enrollment.getCompletedAt()
            );
        }

        EnrollmentCycle cycle = requireActiveCycle(enrollment);
        Optional<AssessmentAttempt> inProgress = attemptRepository.findByEnrollmentCycleIdAndAssessmentTypeAndStatus(
                cycle.getId(), AssessmentType.FINAL_BOSS_MODEL, AttemptStatus.IN_PROGRESS
        );

        int used = Byte.toUnsignedInt(cycle.getFinalBossAttemptsUsed());
        return new FinalBossStatusResponse(
                courseId,
                false,
                enrollment.isFinalBossUnlocked(),
                cycle.getCycleNumber(),
                used,
                Math.max(0, MAX_ATTEMPTS_PER_CYCLE - used),
                config.getQuestionsPerModel(),
                config.getPassingPercentage(),
                inProgress.isPresent(),
                inProgress.map(AssessmentAttempt::getId).orElse(null),
                null,
                null,
                null
        );
    }

    /**
     * FR-EXAM-02..05: Starts a new Final Boss attempt by randomly drawing an unused model slot (1..3)
     * in the active cycle, or resumes the existing IN_PROGRESS Final Boss attempt.
     */
    @Transactional
    public FinalBossAttemptView startOrResumeAttempt(Long studentId, Long courseId) {
        Instant now = Instant.now();
        Enrollment enrollment = requireEnrolledActiveOrCompleted(studentId, courseId);

        if (enrollment.getStatus() == EnrollmentStatus.COMPLETED) {
            throw DomainExceptions.conflict("COURSE_ALREADY_COMPLETED", "You have already completed this course.");
        }
        if (!enrollment.isFinalBossUnlocked()) {
            throw DomainExceptions.forbidden(
                    "FINAL_BOSS_LOCKED",
                    "Complete 100% of course lessons, checks, and exercises to unlock the Final Boss exam."
            );
        }

        CourseVersion version = resolveCourseVersion(enrollment);
        FinalBossConfig config = finalBossConfigRepository.findById(version.getId())
                .orElseThrow(() -> DomainExceptions.notFound("FINAL_BOSS_NOT_FOUND", "Final Boss configuration not found."));
        EnrollmentCycle cycle = requireActiveCycle(enrollment);

        // Resume active IN_PROGRESS attempt if already open (UX_attempts_one_in_progress_boss)
        Optional<AssessmentAttempt> existingInProgress = attemptRepository
                .findByEnrollmentCycleIdAndAssessmentTypeAndStatus(
                        cycle.getId(), AssessmentType.FINAL_BOSS_MODEL, AttemptStatus.IN_PROGRESS
                );
        if (existingInProgress.isPresent()) {
            AssessmentAttempt open = existingInProgress.get();
            return buildAttemptView(open, cycle, courseId);
        }

        List<Byte> availableSlots = availableModelSlots(cycle);
        if (availableSlots.isEmpty()) {
            throw DomainExceptions.conflict(
                    "NO_FINAL_BOSS_ATTEMPTS_REMAINING",
                    "No Final Boss attempts remaining in the active cycle."
            );
        }

        byte chosenSlot = availableSlots.get(secureRandom.nextInt(availableSlots.size()));
        Assessment bossModel = assessmentRepository
                .findByCourseVersionIdAndAssessmentTypeAndModelSlot(
                        version.getId(), AssessmentType.FINAL_BOSS_MODEL, chosenSlot
                )
                .orElseThrow(() -> DomainExceptions.notFound("FINAL_BOSS_MODEL_NOT_FOUND", "Final Boss model not found."));

        List<Question> questions = questionRepository.findByAssessmentIdOrderByDisplayOrderAsc(bossModel.getId());
        if (questions.isEmpty()) {
            throw DomainExceptions.conflict("FINAL_BOSS_EMPTY", "Final Boss model has no questions.");
        }

        int attemptNumber = cycle.claimModelSlot(chosenSlot);
        cycleRepository.saveAndFlush(cycle);

        AssessmentAttempt attempt = AssessmentAttempt.startedFinalBossAttempt(
                enrollment,
                cycle,
                version,
                bossModel,
                attemptNumber,
                questions.size(),
                config.getPassingPercentage(),
                now
        );
        attempt = attemptRepository.saveAndFlush(attempt);

        return buildAttemptView(attempt, cycle, courseId);
    }

    /**
     * FR-EXAM-06..13: Grades and submits an IN_PROGRESS Final Boss attempt.
     * - Pass: +40 XP bonus, terminal COMPLETED enrollment, grades locked, numeric Profile Level +1 (cap 21).
     * - Fail (attempt 1 or 2): returns incorrect-answer review, remaining attempts stay available.
     * - Fail (attempt 3): marks cycle FAILED_RESET, opens Cycle N+1, resets active course progress to 0%
     *   while preserving student's Cumulative Profile XP.
     */
    @Transactional
    public FinalBossSubmissionResult submitAttempt(
            Long studentId,
            Long courseId,
            Long attemptId,
            SubmitAssessmentRequest request
    ) {
        Instant now = Instant.now();
        AssessmentAttempt attempt = attemptRepository.findDetailedById(attemptId)
                .orElseThrow(() -> DomainExceptions.notFound("ATTEMPT_NOT_FOUND", "Final Boss attempt not found."));

        Enrollment enrollment = attempt.getEnrollment();
        if (!enrollment.getStudent().getId().equals(studentId) || !enrollment.getCourse().getId().equals(courseId)) {
            throw DomainExceptions.forbidden("ATTEMPT_ACCESS_DENIED", "You do not have access to this Final Boss attempt.");
        }
        if (attempt.getAssessmentType() != AssessmentType.FINAL_BOSS_MODEL) {
            throw DomainExceptions.badRequest("INVALID_ATTEMPT_TYPE", "Specified attempt is not a Final Boss attempt.");
        }
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            throw DomainExceptions.conflict("ATTEMPT_ALREADY_SUBMITTED", "This Final Boss attempt has already been submitted.");
        }
        if (enrollment.getStatus() != EnrollmentStatus.IN_PROGRESS) {
            throw DomainExceptions.conflict("ENROLLMENT_NOT_IN_PROGRESS", "Course enrollment is no longer in progress.");
        }

        EnrollmentCycle cycle = attempt.getEnrollmentCycle();
        if (cycle.getStatus() != EnrollmentCycleStatus.ACTIVE) {
            throw DomainExceptions.conflict("CYCLE_NOT_ACTIVE", "This Final Boss attempt belongs to an inactive cycle.");
        }
        if (!enrollment.isFinalBossUnlocked()) {
            throw DomainExceptions.forbidden(
                    "FINAL_BOSS_LOCKED",
                    "All required lesson activities must be completed before submitting the Final Boss exam."
            );
        }

        List<Question> questions = questionRepository
                .findByAssessmentIdOrderByDisplayOrderAsc(attempt.getAssessment().getId());
        List<Long> qIds = questions.stream().map(Question::getId).toList();
        Map<Long, Question> questionsById = questions.stream().collect(Collectors.toMap(Question::getId, q -> q));
        Map<Long, Map<Long, QuestionOption>> optionsByQuestionId = new HashMap<>();
        for (QuestionOption opt : questionOptionRepository
                .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(qIds)) {
            optionsByQuestionId
                    .computeIfAbsent(opt.getQuestion().getId(), k -> new HashMap<>())
                    .put(opt.getId(), opt);
        }

        Map<Long, Long> selectedByQ = new HashMap<>();
        for (AnswerSubmissionInput ans : request.answers()) {
            if (!questionsById.containsKey(ans.questionId())) {
                throw DomainExceptions.badRequest(
                        "INVALID_QUESTION_ID",
                        "Question ID " + ans.questionId() + " does not belong to this Final Boss attempt."
                );
            }
            if (selectedByQ.containsKey(ans.questionId())) {
                throw DomainExceptions.badRequest(
                        "DUPLICATE_QUESTION_ANSWER",
                        "Duplicate answer submitted for question ID " + ans.questionId() + "."
                );
            }
            selectedByQ.put(ans.questionId(), ans.selectedOptionId());
        }

        int correctCount = 0;
        List<AssessmentAttemptAnswer> answerRows = new ArrayList<>(questions.size());
        List<IncorrectAnswerReviewItem> incorrectAnswers = new ArrayList<>();

        for (Question q : questions) {
            Long selectedOptId = selectedByQ.get(q.getId());
            QuestionOption selectedOpt = null;
            if (selectedOptId != null) {
                selectedOpt = optionsByQuestionId.getOrDefault(q.getId(), Map.of()).get(selectedOptId);
                if (selectedOpt == null) {
                    throw DomainExceptions.badRequest(
                            "INVALID_OPTION_ID",
                            "Option ID " + selectedOptId + " does not belong to question ID " + q.getId() + "."
                    );
                }
            }
            boolean isCorrect = selectedOpt != null && selectedOpt.isCorrect();
            if (isCorrect) {
                correctCount++;
            } else {
                incorrectAnswers.add(new IncorrectAnswerReviewItem(
                        q.getId(),
                        q.getQuestionText(),
                        selectedOpt != null ? selectedOpt.getId() : null,
                        selectedOpt != null ? selectedOpt.getOptionText() : null
                ));
            }
            answerRows.add(new AssessmentAttemptAnswer(attempt, q, selectedOpt));
        }

        attempt.submitFinalBoss(correctCount, now);
        attempt = attemptRepository.saveAndFlush(attempt);
        attemptAnswerRepository.saveAllAndFlush(answerRows);

        if (Boolean.TRUE.equals(attempt.getPassed())) {
            CompletionOutcome outcome = finalizeCourseCompletion(
                    enrollment,
                    cycle,
                    attempt,
                    XpEventReason.INITIAL_COMPLETION,
                    "boss-bonus:" + attempt.getId(),
                    null,
                    now
            );
            return new FinalBossSubmissionResult(
                    attempt.getId(),
                    cycle.getCycleNumber(),
                    attempt.getAttemptNumber(),
                    attempt.getTotalQuestions(),
                    correctCount,
                    attempt.getEffectiveScorePercentage(),
                    attempt.getPassingPercentageSnapshot(),
                    true,
                    true,
                    false,
                    null,
                    0,
                    outcome.bonusXpAwarded(),
                    enrollment.getCurrentCourseXp(),
                    enrollment.getProgressPercentage(),
                    outcome.updatedProfileLevel(),
                    outcome.updatedCumulativeXp(),
                    attempt.getSubmittedAt(),
                    incorrectAnswers
            );
        }

        // Failed attempt
        int used = Byte.toUnsignedInt(cycle.getFinalBossAttemptsUsed());
        boolean cycleResetTriggered = false;
        Integer nextCycleNumber = null;
        int attemptsRemaining = Math.max(0, MAX_ATTEMPTS_PER_CYCLE - used);

        if (used >= MAX_ATTEMPTS_PER_CYCLE) {
            // FR-EXAM-09..10: 3rd failure triggers Cycle Reset -> mark old cycle FAILED_RESET, create Cycle N+1
            cycleResetTriggered = true;
            cycle.markFailedReset(now);
            cycleRepository.saveAndFlush(cycle);

            int nextNum = cycle.getCycleNumber() + 1;
            nextCycleNumber = nextNum;
            cycleRepository.saveAndFlush(new EnrollmentCycle(enrollment, nextNum, now));

            enrollment.resetForNewCycle(nextNum, now);
            enrollmentRepository.saveAndFlush(enrollment);
            attemptsRemaining = MAX_ATTEMPTS_PER_CYCLE;
        }

        StudentProfile profile = studentProfileRepository.findById(studentId)
                .orElseThrow(() -> DomainExceptions.notFound("STUDENT_PROFILE_NOT_FOUND", "Student profile not found."));

        return new FinalBossSubmissionResult(
                attempt.getId(),
                cycle.getCycleNumber(),
                attempt.getAttemptNumber(),
                attempt.getTotalQuestions(),
                correctCount,
                attempt.getEffectiveScorePercentage(),
                attempt.getPassingPercentageSnapshot(),
                false,
                false,
                cycleResetTriggered,
                nextCycleNumber,
                attemptsRemaining,
                0,
                enrollment.getCurrentCourseXp(),
                enrollment.getProgressPercentage(),
                profile.getProfileLevel() != null ? Byte.toUnsignedInt(profile.getProfileLevel()) : null,
                profile.getCumulativeXp(),
                attempt.getSubmittedAt(),
                incorrectAnswers
        );
    }

    /**
     * Shared atomic completion routine used both on Final Boss pass and on an instructor
     * raising a failed active-cycle Final Boss grade to passing.
     */
    @Transactional
    public CompletionOutcome finalizeCourseCompletion(
            Enrollment enrollment,
            EnrollmentCycle cycle,
            AssessmentAttempt passingBossAttempt,
            XpEventReason bonusReason,
            String bonusIdempotencyKey,
            Long referenceAuditLogId,
            Instant now
    ) {
        int bonusAwarded = xpLedgerService.creditActivityXp(
                enrollment,
                cycle,
                XpActivityType.FINAL_BOSS_BONUS,
                null,
                bonusReason,
                bonusIdempotencyKey,
                passingBossAttempt.getId(),
                referenceAuditLogId,
                now
        );

        int completedCourseXp = enrollment.getCurrentCourseXp() + XpActivityType.FINAL_BOSS_BONUS.fixedXp();

        cycle.markPassed(now);
        cycleRepository.saveAndFlush(cycle);

        enrollment.completeCourse(
                passingBossAttempt.getCourseVersion().getId(),
                completedCourseXp,
                passingBossAttempt.getId(),
                now
        );
        enrollmentRepository.saveAndFlush(enrollment);

        StudentProfile profile = studentProfileRepository.findById(enrollment.getStudent().getId())
                .orElseThrow(() -> DomainExceptions.notFound("STUDENT_PROFILE_NOT_FOUND", "Student profile not found."));
        profile.recordCompletedCourse(now);
        studentProfileRepository.saveAndFlush(profile);

        return new CompletionOutcome(
                bonusAwarded,
                profile.getProfileLevel() != null ? Byte.toUnsignedInt(profile.getProfileLevel()) : null,
                profile.getCumulativeXp()
        );
    }

    private FinalBossAttemptView buildAttemptView(AssessmentAttempt attempt, EnrollmentCycle cycle, Long courseId) {
        List<Question> questions = questionRepository
                .findByAssessmentIdOrderByDisplayOrderAsc(attempt.getAssessment().getId());
        List<Long> qIds = questions.stream().map(Question::getId).toList();
        Map<Long, List<QuestionOption>> optionsByQ = new HashMap<>();
        if (!qIds.isEmpty()) {
            for (QuestionOption opt : questionOptionRepository
                    .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(qIds)) {
                optionsByQ.computeIfAbsent(opt.getQuestion().getId(), k -> new ArrayList<>()).add(opt);
            }
        }

        // Security: NEVER expose isCorrect to student!
        List<StudentQuestionView> questionViews = questions.stream().map(q -> {
            List<StudentOptionView> opts = optionsByQ.getOrDefault(q.getId(), List.of()).stream()
                    .map(o -> new StudentOptionView(o.getId(), o.getOptionText(), Byte.toUnsignedInt(o.getDisplayOrder())))
                    .toList();
            return new StudentQuestionView(q.getId(), q.getQuestionType(), q.getQuestionText(), q.getDisplayOrder(), opts);
        }).toList();

        int remaining = Math.max(0, MAX_ATTEMPTS_PER_CYCLE - Byte.toUnsignedInt(cycle.getFinalBossAttemptsUsed()));
        return new FinalBossAttemptView(
                attempt.getId(),
                courseId,
                cycle.getCycleNumber(),
                attempt.getAttemptNumber(),
                remaining,
                attempt.getTotalQuestions(),
                attempt.getPassingPercentageSnapshot(),
                attempt.getStartedAt(),
                questionViews
        );
    }

    private Enrollment requireEnrolledActiveOrCompleted(Long studentId, Long courseId) {
        Enrollment enrollment = enrollmentRepository.findDetailedByStudentIdAndCourseId(studentId, courseId)
                .orElseThrow(() -> DomainExceptions.forbidden("ENROLLMENT_REQUIRED", "You must be enrolled in this course."));
        if (enrollment.getStatus() != EnrollmentStatus.IN_PROGRESS
                && enrollment.getStatus() != EnrollmentStatus.COMPLETED) {
            throw DomainExceptions.conflict("ADVENTURE_NOT_ACTIVE", "Course adventure must be in progress.");
        }
        return enrollment;
    }

    private CourseVersion resolveCourseVersion(Enrollment enrollment) {
        Long versionId = enrollment.getStatus() == EnrollmentStatus.COMPLETED
                && enrollment.getCompletedCourseVersionId() != null
                ? enrollment.getCompletedCourseVersionId()
                : enrollment.getCourse().getCurrentPublishedVersionId();
        return courseVersionRepository.findDetailedById(versionId)
                .orElseThrow(() -> DomainExceptions.notFound("COURSE_VERSION_NOT_FOUND", "Course version not found."));
    }

    private EnrollmentCycle requireActiveCycle(Enrollment enrollment) {
        return cycleRepository
                .findByEnrollmentIdAndCycleNumber(enrollment.getId(), enrollment.getActiveCycleNumber())
                .orElseThrow(() -> DomainExceptions.notFound("ACTIVE_CYCLE_NOT_FOUND", "Active learning cycle not found."));
    }

    private static List<Byte> availableModelSlots(EnrollmentCycle cycle) {
        List<Byte> slots = new ArrayList<>(3);
        if (!cycle.isUsedModelSlot1()) {
            slots.add((byte) 1);
        }
        if (!cycle.isUsedModelSlot2()) {
            slots.add((byte) 2);
        }
        if (!cycle.isUsedModelSlot3()) {
            slots.add((byte) 3);
        }
        return slots;
    }

    public record CompletionOutcome(
            int bonusXpAwarded,
            Integer updatedProfileLevel,
            long updatedCumulativeXp
    ) {
    }
}
