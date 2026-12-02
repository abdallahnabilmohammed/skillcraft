package com.skillcraft.learning;

import com.skillcraft.course.Assessment;
import com.skillcraft.course.AssessmentRepository;
import com.skillcraft.course.AssessmentType;
import com.skillcraft.course.CourseVersion;
import com.skillcraft.course.CourseVersionRepository;
import com.skillcraft.course.LearningMaterial;
import com.skillcraft.course.LearningMaterialRepository;
import com.skillcraft.course.Lesson;
import com.skillcraft.course.LessonRepository;
import com.skillcraft.course.Question;
import com.skillcraft.course.QuestionOption;
import com.skillcraft.course.QuestionOptionRepository;
import com.skillcraft.course.QuestionRepository;
import com.skillcraft.course.VideoSourceType;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentCycle;
import com.skillcraft.enrollment.EnrollmentCycleRepository;
import com.skillcraft.enrollment.EnrollmentRepository;
import com.skillcraft.enrollment.EnrollmentStatus;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.learning.dto.AnswerSubmissionInput;
import com.skillcraft.learning.dto.AssessmentSubmissionResult;
import com.skillcraft.learning.dto.AttemptSummaryView;
import com.skillcraft.learning.dto.ClassroomCourseView;
import com.skillcraft.learning.dto.ClassroomLessonView;
import com.skillcraft.learning.dto.ClassroomMaterialView;
import com.skillcraft.learning.dto.GradedAnswerFeedback;
import com.skillcraft.learning.dto.StudentAssessmentView;
import com.skillcraft.learning.dto.StudentOptionView;
import com.skillcraft.learning.dto.StudentQuestionView;
import com.skillcraft.learning.dto.SubmitAssessmentRequest;
import com.skillcraft.learning.dto.VideoCompletionResult;
import com.skillcraft.media.MediaFile;
import com.skillcraft.xp.ProgressionRecalculationService;
import com.skillcraft.xp.XpActivityType;
import com.skillcraft.xp.XpEventReason;
import com.skillcraft.xp.XpLedgerService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClassroomLearningService {

    private final EnrollmentRepository enrollmentRepository;
    private final EnrollmentCycleRepository cycleRepository;
    private final CourseVersionRepository courseVersionRepository;
    private final LessonRepository lessonRepository;
    private final LearningMaterialRepository learningMaterialRepository;
    private final AssessmentRepository assessmentRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final LessonVideoCompletionRepository videoCompletionRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final AssessmentAttemptAnswerRepository attemptAnswerRepository;
    private final XpLedgerService xpLedgerService;
    private final ProgressionRecalculationService progressionService;

    public ClassroomLearningService(
            EnrollmentRepository enrollmentRepository,
            EnrollmentCycleRepository cycleRepository,
            CourseVersionRepository courseVersionRepository,
            LessonRepository lessonRepository,
            LearningMaterialRepository learningMaterialRepository,
            AssessmentRepository assessmentRepository,
            QuestionRepository questionRepository,
            QuestionOptionRepository questionOptionRepository,
            LessonVideoCompletionRepository videoCompletionRepository,
            AssessmentAttemptRepository attemptRepository,
            AssessmentAttemptAnswerRepository attemptAnswerRepository,
            XpLedgerService xpLedgerService,
            ProgressionRecalculationService progressionService
    ) {
        this.enrollmentRepository = enrollmentRepository;
        this.cycleRepository = cycleRepository;
        this.courseVersionRepository = courseVersionRepository;
        this.lessonRepository = lessonRepository;
        this.learningMaterialRepository = learningMaterialRepository;
        this.assessmentRepository = assessmentRepository;
        this.questionRepository = questionRepository;
        this.questionOptionRepository = questionOptionRepository;
        this.videoCompletionRepository = videoCompletionRepository;
        this.attemptRepository = attemptRepository;
        this.attemptAnswerRepository = attemptAnswerRepository;
        this.xpLedgerService = xpLedgerService;
        this.progressionService = progressionService;
    }

    @Transactional(readOnly = true)
    public ClassroomCourseView getClassroom(Long studentId, Long courseId) {
        ClassroomContext ctx = loadClassroomContext(studentId, courseId);
        CourseVersion version = ctx.version();
        Enrollment enrollment = ctx.enrollment();
        EnrollmentCycle cycle = ctx.cycle();

        List<Lesson> lessons = lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(version.getId());
        List<LearningMaterial> materials = learningMaterialRepository
                .findByCourseVersionIdOrderByDisplayOrderAsc(version.getId());
        List<Assessment> assessments = assessmentRepository.findByCourseVersionId(version.getId());

        Map<UUID, Assessment> checksByKey = new HashMap<>();
        Map<UUID, Assessment> exercisesByKey = new HashMap<>();
        List<Long> lessonAssessmentIds = new ArrayList<>();
        for (Assessment a : assessments) {
            if (a.getAssessmentType() == AssessmentType.LESSON_CHECK && a.getLessonKey() != null) {
                checksByKey.put(a.getLessonKey(), a);
                lessonAssessmentIds.add(a.getId());
            } else if (a.getAssessmentType() == AssessmentType.LESSON_EXERCISE && a.getLessonKey() != null) {
                exercisesByKey.put(a.getLessonKey(), a);
                lessonAssessmentIds.add(a.getId());
            }
        }

        Map<Long, Integer> questionCounts = new HashMap<>();
        if (!lessonAssessmentIds.isEmpty()) {
            for (Question q : questionRepository
                    .findByAssessmentIdInOrderByAssessmentIdAscDisplayOrderAsc(lessonAssessmentIds)) {
                questionCounts.merge(q.getAssessment().getId(), 1, Integer::sum);
            }
        }

        Set<UUID> completedVideos = videoCompletionRepository.findByEnrollmentCycleId(cycle.getId()).stream()
                .map(LessonVideoCompletion::getLessonKey)
                .collect(Collectors.toSet());

        List<AssessmentAttempt> submittedAttempts = attemptRepository
                .findByEnrollmentCycleIdAndStatus(cycle.getId(), AttemptStatus.SUBMITTED);
        Set<UUID> passedChecks = new HashSet<>();
        Set<UUID> passedExercises = new HashSet<>();
        for (AssessmentAttempt a : submittedAttempts) {
            if (a.isReviewPractice() || !Boolean.TRUE.equals(a.getPassed()) || a.getLessonKey() == null) {
                continue;
            }
            if (a.getAssessmentType() == AssessmentType.LESSON_CHECK) {
                passedChecks.add(a.getLessonKey());
            } else if (a.getAssessmentType() == AssessmentType.LESSON_EXERCISE) {
                passedExercises.add(a.getLessonKey());
            }
        }

        boolean isCompletedCourse = enrollment.getStatus() == EnrollmentStatus.COMPLETED;
        List<ClassroomLessonView> lessonViews = new ArrayList<>(lessons.size());
        boolean previousPrerequisiteMet = true;
        for (Lesson lesson : lessons) {
            UUID key = lesson.getLessonKey();
            Assessment check = checksByKey.get(key);
            Assessment exercise = exercisesByKey.get(key);
            boolean unlocked = isCompletedCourse || previousPrerequisiteMet;
            boolean videoDone = completedVideos.contains(key);
            boolean checkPassed = passedChecks.contains(key);
            boolean exerciseUnlocked = unlocked && (isCompletedCourse || checkPassed);
            boolean exercisePassed = checkPassed && passedExercises.contains(key);
            int lessonXp = (videoDone ? 10 : 0)
                    + (checkPassed ? 10 : 0)
                    + (exercisePassed ? 20 : 0);

            String videoStreamUrl = unlocked
                    && lesson.getVideoSourceType() == VideoSourceType.UPLOADED_FILE
                    && lesson.getVideoMedia() != null
                    ? "/api/v1/media/files/" + lesson.getVideoMedia().getPublicId()
                    : null;
            String externalVideoEmbedUrl = unlocked ? lesson.getExternalVideoEmbedUrl() : null;

            lessonViews.add(new ClassroomLessonView(
                    lesson.getId(),
                    key,
                    lesson.getTitle(),
                    lesson.getDescription(),
                    lesson.getDisplayOrder(),
                    unlocked,
                    lesson.getVideoSourceType(),
                    videoStreamUrl,
                    lesson.getExternalVideoProvider(),
                    externalVideoEmbedUrl,
                    videoDone,
                    checkPassed,
                    check != null ? questionCounts.getOrDefault(check.getId(), 0) : 0,
                    check != null && check.getPassingCorrectCount() != null ? check.getPassingCorrectCount() : 4,
                    exerciseUnlocked,
                    exercisePassed,
                    exercise != null ? questionCounts.getOrDefault(exercise.getId(), 0) : 0,
                    exercise != null && exercise.getPassingCorrectCount() != null ? exercise.getPassingCorrectCount() : 1,
                    lessonXp
            ));

            // Sequential gate: unlocking the next lesson requires completing this lesson's video AND passing its 5-question check
            previousPrerequisiteMet = previousPrerequisiteMet && videoDone && checkPassed;
        }

        List<ClassroomMaterialView> materialViews = materials.stream().map(m -> {
            MediaFile mf = m.getMediaFile();
            return new ClassroomMaterialView(
                    m.getId(),
                    m.getTitle(),
                    m.getDescription(),
                    m.getDisplayOrder(),
                    mf.getOriginalFilename(),
                    mf.getMimeType(),
                    mf.getSizeBytes(),
                    "/api/v1/media/files/" + mf.getPublicId() + "?download=true"
            );
        }).toList();

        return new ClassroomCourseView(
                enrollment.getId(),
                enrollment.getCourse().getId(),
                version.getId(),
                version.getVersionNumber(),
                version.getName(),
                version.getDescription(),
                version.getCategory().getName(),
                Byte.toUnsignedInt(version.getDifficultyLevel()),
                version.getCourseImageMedia() != null
                        ? "/api/v1/media/files/" + version.getCourseImageMedia().getPublicId()
                        : null,
                enrollment.getCourse().getInstructor().getDisplayName(),
                enrollment.getStatus(),
                enrollment.getActiveCycleNumber(),
                Byte.toUnsignedInt(cycle.getFinalBossAttemptsUsed()),
                enrollment.getCurrentCourseXp(),
                version.getTotalRequiredLessonXp(),
                enrollment.getProgressPercentage(),
                enrollment.isFinalBossUnlocked(),
                enrollment.isGradesLocked(),
                lessonViews,
                materialViews
        );
    }

    /**
     * FR-LEARN-03: Explicit Mark Video Completed -> +10 XP (idempotent per active cycle).
     */
    @Transactional
    public VideoCompletionResult markVideoCompleted(Long studentId, Long courseId, UUID lessonKey) {
        Instant now = Instant.now();
        ClassroomContext ctx = loadClassroomContext(studentId, courseId);
        Enrollment enrollment = ctx.enrollment();
        EnrollmentCycle cycle = ctx.cycle();
        CourseVersion version = ctx.version();

        Lesson lesson = findUnlockedLessonInVersion(enrollment, cycle, version.getId(), lessonKey);

        if (enrollment.getStatus() == EnrollmentStatus.COMPLETED) {
            return new VideoCompletionResult(
                    lessonKey,
                    true,
                    0,
                    enrollment.getCurrentCourseXp(),
                    version.getTotalRequiredLessonXp(),
                    enrollment.getProgressPercentage(),
                    enrollment.isFinalBossUnlocked(),
                    now
            );
        }

        if (videoCompletionRepository.existsByEnrollmentCycleIdAndLessonKey(cycle.getId(), lessonKey)) {
            return new VideoCompletionResult(
                    lessonKey,
                    true,
                    0,
                    enrollment.getCurrentCourseXp(),
                    version.getTotalRequiredLessonXp(),
                    enrollment.getProgressPercentage(),
                    enrollment.isFinalBossUnlocked(),
                    now
            );
        }

        videoCompletionRepository.saveAndFlush(new LessonVideoCompletion(enrollment, cycle, version, lesson, now));

        String idempotencyKey = "video:" + cycle.getId() + ":" + lessonKey;
        int profileDelta = xpLedgerService.creditActivityXp(
                enrollment,
                cycle,
                XpActivityType.VIDEO_COMPLETION,
                lessonKey,
                XpEventReason.INITIAL_COMPLETION,
                idempotencyKey,
                null,
                null,
                now
        );

        enrollment = progressionService.recalculateActiveCourseProgress(enrollment, cycle, version, now);

        return new VideoCompletionResult(
                lessonKey,
                false,
                profileDelta,
                enrollment.getCurrentCourseXp(),
                version.getTotalRequiredLessonXp(),
                enrollment.getProgressPercentage(),
                enrollment.isFinalBossUnlocked(),
                now
        );
    }

    /**
     * FR-LEARN-04: Load Lesson Check questions WITHOUT answer keys.
     */
    @Transactional(readOnly = true)
    public StudentAssessmentView getLessonCheck(Long studentId, Long courseId, UUID lessonKey) {
        ClassroomContext ctx = loadClassroomContext(studentId, courseId);
        Lesson lesson = findUnlockedLessonInVersion(ctx.enrollment(), ctx.cycle(), ctx.version().getId(), lessonKey);
        Assessment check = assessmentRepository
                .findByCourseVersionIdAndLessonKeyAndAssessmentType(
                        ctx.version().getId(), lessonKey, AssessmentType.LESSON_CHECK
                )
                .orElseThrow(() -> DomainExceptions.notFound("ASSESSMENT_NOT_FOUND", "Lesson Check not found."));

        boolean reviewPracticeMode = ctx.enrollment().getStatus() == EnrollmentStatus.COMPLETED
                || attemptRepository.existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                        ctx.cycle().getId(), AssessmentType.LESSON_CHECK, lessonKey
                );

        return buildStudentAssessmentView(check, lesson.getTitle(), ctx.cycle().getId(), reviewPracticeMode);
    }

    /**
     * FR-LEARN-05..06 & P3-C2: Submit Lesson Check (5 questions, >= 4/5 passes).
     * Awards +10 XP on first graded pass; restores any valid suspended Exercise +20 XP per D3;
     * records retakes after passing as immutable Review Practice (0 XP).
     */
    @Transactional
    public AssessmentSubmissionResult submitLessonCheck(
            Long studentId,
            Long courseId,
            UUID lessonKey,
            SubmitAssessmentRequest request
    ) {
        Instant now = Instant.now();
        ClassroomContext ctx = loadClassroomContext(studentId, courseId);
        Enrollment enrollment = ctx.enrollment();
        EnrollmentCycle cycle = ctx.cycle();
        CourseVersion version = ctx.version();

        findUnlockedLessonInVersion(enrollment, cycle, version.getId(), lessonKey);
        Assessment check = assessmentRepository
                .findByCourseVersionIdAndLessonKeyAndAssessmentType(
                        version.getId(), lessonKey, AssessmentType.LESSON_CHECK
                )
                .orElseThrow(() -> DomainExceptions.notFound("ASSESSMENT_NOT_FOUND", "Lesson Check not found."));

        boolean alreadyPassedGraded = attemptRepository
                .existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                        cycle.getId(), AssessmentType.LESSON_CHECK, lessonKey
                );
        boolean reviewPractice = enrollment.getStatus() == EnrollmentStatus.COMPLETED || alreadyPassedGraded;

        GradedSubmission graded = gradeAndPersistLessonAttempt(
                enrollment, cycle, version, check, reviewPractice, request.answers(), now
        );

        int profileDelta = 0;
        if (!reviewPractice && Boolean.TRUE.equals(graded.attempt().getPassed())) {
            profileDelta += xpLedgerService.creditActivityXp(
                    enrollment,
                    cycle,
                    XpActivityType.LESSON_CHECK_PASS,
                    lessonKey,
                    XpEventReason.INITIAL_COMPLETION,
                    "check-pass:" + graded.attempt().getId(),
                    graded.attempt().getId(),
                    null,
                    now
            );

            // D3: If student already had a valid passing graded Exercise attempt that was suspended, restore its 20 XP!
            boolean hasPassingGradedExercise = attemptRepository
                    .existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                            cycle.getId(), AssessmentType.LESSON_EXERCISE, lessonKey
                    );
            if (hasPassingGradedExercise) {
                profileDelta += xpLedgerService.creditActivityXp(
                        enrollment,
                        cycle,
                        XpActivityType.LESSON_EXERCISE_PASS,
                        lessonKey,
                        XpEventReason.PREREQUISITE_UNLOCK_RESTORE,
                        "exercise-restore:" + graded.attempt().getId(),
                        graded.attempt().getId(),
                        null,
                        now
                );
            }

            enrollment = progressionService.recalculateActiveCourseProgress(enrollment, cycle, version, now);
        }

        boolean exerciseUnlocked = enrollment.getStatus() == EnrollmentStatus.COMPLETED
                || alreadyPassedGraded
                || Boolean.TRUE.equals(graded.attempt().getPassed());

        return toSubmissionResult(graded, profileDelta, exerciseUnlocked, enrollment, version);
    }

    /**
     * FR-LEARN-07: Load Lesson Exercise questions WITHOUT answer keys (gated behind passing Lesson Check).
     */
    @Transactional(readOnly = true)
    public StudentAssessmentView getLessonExercise(Long studentId, Long courseId, UUID lessonKey) {
        ClassroomContext ctx = loadClassroomContext(studentId, courseId);
        Lesson lesson = findUnlockedLessonInVersion(ctx.enrollment(), ctx.cycle(), ctx.version().getId(), lessonKey);
        requireExerciseUnlocked(ctx.enrollment(), ctx.cycle(), lessonKey);

        Assessment exercise = assessmentRepository
                .findByCourseVersionIdAndLessonKeyAndAssessmentType(
                        ctx.version().getId(), lessonKey, AssessmentType.LESSON_EXERCISE
                )
                .orElseThrow(() -> DomainExceptions.notFound("ASSESSMENT_NOT_FOUND", "Lesson Exercise not found."));

        boolean reviewPracticeMode = ctx.enrollment().getStatus() == EnrollmentStatus.COMPLETED
                || attemptRepository.existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                        ctx.cycle().getId(), AssessmentType.LESSON_EXERCISE, lessonKey
                );

        return buildStudentAssessmentView(exercise, lesson.getTitle(), ctx.cycle().getId(), reviewPracticeMode);
    }

    /**
     * FR-LEARN-07..08 & P3-C2: Submit Lesson Exercise (gated behind Lesson Check pass).
     * Awards +20 XP on graded pass; retakes after passing are immutable Review Practice (0 XP).
     */
    @Transactional
    public AssessmentSubmissionResult submitLessonExercise(
            Long studentId,
            Long courseId,
            UUID lessonKey,
            SubmitAssessmentRequest request
    ) {
        Instant now = Instant.now();
        ClassroomContext ctx = loadClassroomContext(studentId, courseId);
        Enrollment enrollment = ctx.enrollment();
        EnrollmentCycle cycle = ctx.cycle();
        CourseVersion version = ctx.version();

        findUnlockedLessonInVersion(enrollment, cycle, version.getId(), lessonKey);
        requireExerciseUnlocked(enrollment, cycle, lessonKey);

        Assessment exercise = assessmentRepository
                .findByCourseVersionIdAndLessonKeyAndAssessmentType(
                        version.getId(), lessonKey, AssessmentType.LESSON_EXERCISE
                )
                .orElseThrow(() -> DomainExceptions.notFound("ASSESSMENT_NOT_FOUND", "Lesson Exercise not found."));

        boolean alreadyPassedGraded = attemptRepository
                .existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                        cycle.getId(), AssessmentType.LESSON_EXERCISE, lessonKey
                );
        boolean reviewPractice = enrollment.getStatus() == EnrollmentStatus.COMPLETED || alreadyPassedGraded;

        GradedSubmission graded = gradeAndPersistLessonAttempt(
                enrollment, cycle, version, exercise, reviewPractice, request.answers(), now
        );

        int profileDelta = 0;
        if (!reviewPractice && Boolean.TRUE.equals(graded.attempt().getPassed())) {
            profileDelta = xpLedgerService.creditActivityXp(
                    enrollment,
                    cycle,
                    XpActivityType.LESSON_EXERCISE_PASS,
                    lessonKey,
                    XpEventReason.INITIAL_COMPLETION,
                    "exercise-pass:" + graded.attempt().getId(),
                    graded.attempt().getId(),
                    null,
                    now
            );
            enrollment = progressionService.recalculateActiveCourseProgress(enrollment, cycle, version, now);
        }

        return toSubmissionResult(graded, profileDelta, true, enrollment, version);
    }

    // ---- Internal helpers ----

    private ClassroomContext loadClassroomContext(Long studentId, Long courseId) {
        Enrollment enrollment = enrollmentRepository.findDetailedByStudentIdAndCourseId(studentId, courseId)
                .orElseThrow(() -> DomainExceptions.forbidden(
                        "ENROLLMENT_REQUIRED",
                        "You must be enrolled in this course to access its classroom content."
                ));

        if (enrollment.getStatus() == EnrollmentStatus.NOT_STARTED) {
            throw DomainExceptions.conflict(
                    "ADVENTURE_NOT_STARTED",
                    "Click Start Adventure before accessing course lessons."
            );
        }
        if (enrollment.getStatus() != EnrollmentStatus.IN_PROGRESS
                && enrollment.getStatus() != EnrollmentStatus.COMPLETED) {
            throw DomainExceptions.forbidden(
                    "ENROLLMENT_REQUIRED",
                    "Your enrollment is not active for this course."
            );
        }

        Long targetVersionId = enrollment.getStatus() == EnrollmentStatus.COMPLETED
                && enrollment.getCompletedCourseVersionId() != null
                ? enrollment.getCompletedCourseVersionId()
                : enrollment.getCourse().getCurrentPublishedVersionId();

        CourseVersion version = courseVersionRepository.findDetailedById(targetVersionId)
                .orElseThrow(() -> DomainExceptions.notFound("COURSE_VERSION_NOT_FOUND", "Course version not found."));

        EnrollmentCycle cycle = cycleRepository
                .findByEnrollmentIdAndCycleNumber(enrollment.getId(), enrollment.getActiveCycleNumber())
                .orElseThrow(() -> DomainExceptions.notFound("ACTIVE_CYCLE_NOT_FOUND", "Active learning cycle not found."));

        return new ClassroomContext(enrollment, cycle, version);
    }

    private Lesson findUnlockedLessonInVersion(
            Enrollment enrollment,
            EnrollmentCycle cycle,
            Long versionId,
            UUID lessonKey
    ) {
        List<Lesson> lessons = lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(versionId);
        int targetIndex = -1;
        for (int i = 0; i < lessons.size(); i++) {
            if (lessons.get(i).getLessonKey().equals(lessonKey)) {
                targetIndex = i;
                break;
            }
        }
        if (targetIndex < 0) {
            throw DomainExceptions.notFound("LESSON_NOT_FOUND", "Lesson not found in this course.");
        }

        if (enrollment.getStatus() != EnrollmentStatus.COMPLETED && targetIndex > 0) {
            for (int i = 0; i < targetIndex; i++) {
                Lesson prev = lessons.get(i);
                boolean prevVideoDone = videoCompletionRepository
                        .existsByEnrollmentCycleIdAndLessonKey(cycle.getId(), prev.getLessonKey());
                boolean prevCheckPassed = attemptRepository
                        .existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                                cycle.getId(), AssessmentType.LESSON_CHECK, prev.getLessonKey()
                        );
                if (!prevVideoDone || !prevCheckPassed) {
                    throw DomainExceptions.forbidden(
                            "LESSON_LOCKED",
                            "Complete Lesson " + prev.getDisplayOrder() + " (\"" + prev.getTitle()
                                    + "\") video and pass its 5-question Lesson Check before accessing this lesson."
                    );
                }
            }
        }
        return lessons.get(targetIndex);
    }

    private void requireExerciseUnlocked(Enrollment enrollment, EnrollmentCycle cycle, UUID lessonKey) {
        if (enrollment.getStatus() == EnrollmentStatus.COMPLETED) {
            return;
        }
        boolean checkPassed = attemptRepository
                .existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                        cycle.getId(), AssessmentType.LESSON_CHECK, lessonKey
                );
        if (!checkPassed) {
            throw DomainExceptions.forbidden(
                    "EXERCISE_LOCKED",
                    "You must pass this lesson's Lesson Check (>= 4/5) before unlocking the Exercise."
            );
        }
    }

    private StudentAssessmentView buildStudentAssessmentView(
            Assessment assessment,
            String lessonTitle,
            Long cycleId,
            boolean reviewPracticeMode
    ) {
        List<Question> questions = questionRepository.findByAssessmentIdOrderByDisplayOrderAsc(assessment.getId());
        List<Long> qIds = questions.stream().map(Question::getId).toList();
        Map<Long, List<QuestionOption>> optionsByQuestion = new HashMap<>();
        if (!qIds.isEmpty()) {
            for (QuestionOption opt : questionOptionRepository
                    .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(qIds)) {
                optionsByQuestion.computeIfAbsent(opt.getQuestion().getId(), k -> new ArrayList<>()).add(opt);
            }
        }

        // Security: NEVER expose QuestionOption.isCorrect in student question payload!
        List<StudentQuestionView> questionViews = questions.stream().map(q -> {
            List<StudentOptionView> opts = optionsByQuestion.getOrDefault(q.getId(), List.of()).stream()
                    .map(o -> new StudentOptionView(o.getId(), o.getOptionText(), Byte.toUnsignedInt(o.getDisplayOrder())))
                    .toList();
            return new StudentQuestionView(q.getId(), q.getQuestionType(), q.getQuestionText(), q.getDisplayOrder(), opts);
        }).toList();

        List<AttemptSummaryView> recentAttempts = attemptRepository
                .findByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyOrderBySubmittedAtDescIdDesc(
                        cycleId, assessment.getAssessmentType(), assessment.getLessonKey()
                )
                .stream()
                .filter(a -> a.getStatus() == AttemptStatus.SUBMITTED)
                .map(a -> new AttemptSummaryView(
                        a.getId(),
                        a.getAttemptNumber(),
                        a.isReviewPractice(),
                        a.getTotalQuestions(),
                        a.getEffectiveCorrectCount(),
                        a.getEffectiveScorePercentage(),
                        Boolean.TRUE.equals(a.getPassed()),
                        a.isGradeOverridden(),
                        a.getSubmittedAt()
                ))
                .toList();

        return new StudentAssessmentView(
                assessment.getId(),
                assessment.getAssessmentType(),
                assessment.getLessonKey(),
                lessonTitle,
                questions.size(),
                assessment.getPassingCorrectCount(),
                reviewPracticeMode,
                questionViews,
                recentAttempts
        );
    }

    private GradedSubmission gradeAndPersistLessonAttempt(
            Enrollment enrollment,
            EnrollmentCycle cycle,
            CourseVersion version,
            Assessment assessment,
            boolean reviewPractice,
            List<AnswerSubmissionInput> submittedAnswers,
            Instant now
    ) {
        List<Question> questions = questionRepository.findByAssessmentIdOrderByDisplayOrderAsc(assessment.getId());
        if (questions.isEmpty()) {
            throw DomainExceptions.conflict("ASSESSMENT_EMPTY", "Assessment has no questions configured.");
        }

        List<Long> qIds = questions.stream().map(Question::getId).toList();
        Map<Long, Question> questionsById = questions.stream().collect(Collectors.toMap(Question::getId, q -> q));
        Map<Long, Map<Long, QuestionOption>> optionsByQuestionId = new HashMap<>();
        for (QuestionOption opt : questionOptionRepository
                .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(qIds)) {
            optionsByQuestionId
                    .computeIfAbsent(opt.getQuestion().getId(), k -> new HashMap<>())
                    .put(opt.getId(), opt);
        }

        Map<Long, Long> selectedOptionByQuestionId = new HashMap<>();
        for (AnswerSubmissionInput ans : submittedAnswers) {
            if (!questionsById.containsKey(ans.questionId())) {
                throw DomainExceptions.badRequest(
                        "INVALID_QUESTION_ID",
                        "Question ID " + ans.questionId() + " does not belong to this assessment."
                );
            }
            if (selectedOptionByQuestionId.containsKey(ans.questionId())) {
                throw DomainExceptions.badRequest(
                        "DUPLICATE_QUESTION_ANSWER",
                        "Duplicate answer submitted for question ID " + ans.questionId() + "."
                );
            }
            selectedOptionByQuestionId.put(ans.questionId(), ans.selectedOptionId());
        }

        int correctCount = 0;
        List<GradedAnswerFeedback> feedback = new ArrayList<>(questions.size());
        Map<Long, QuestionOption> resolvedOptions = new HashMap<>();

        for (Question q : questions) {
            Long selectedOptId = selectedOptionByQuestionId.get(q.getId());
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
            }
            resolvedOptions.put(q.getId(), selectedOpt);
            feedback.add(new GradedAnswerFeedback(q.getId(), selectedOptId, isCorrect));
        }

        int nextAttemptNum = attemptRepository.findMaxLessonAttemptNumber(
                cycle.getId(), assessment.getAssessmentType(), assessment.getLessonKey()
        ) + 1;
        AssessmentAttempt attempt = AssessmentAttempt.submittedLessonAssessment(
                enrollment,
                cycle,
                version,
                assessment,
                nextAttemptNum,
                reviewPractice,
                questions.size(),
                assessment.getPassingCorrectCount(),
                correctCount,
                now
        );
        attempt = attemptRepository.saveAndFlush(attempt);

        List<AssessmentAttemptAnswer> answerRows = new ArrayList<>(questions.size());
        for (Question q : questions) {
            answerRows.add(new AssessmentAttemptAnswer(attempt, q, resolvedOptions.get(q.getId())));
        }
        attemptAnswerRepository.saveAllAndFlush(answerRows);

        return new GradedSubmission(attempt, feedback);
    }

    private static AssessmentSubmissionResult toSubmissionResult(
            GradedSubmission graded,
            int profileXpDelta,
            boolean exerciseUnlocked,
            Enrollment enrollment,
            CourseVersion version
    ) {
        AssessmentAttempt a = graded.attempt();
        return new AssessmentSubmissionResult(
                a.getId(),
                a.getAssessmentType(),
                a.getLessonKey(),
                a.getAttemptNumber(),
                a.isReviewPractice(),
                a.getTotalQuestions(),
                a.getEffectiveCorrectCount(),
                a.getPassingCorrectCountSnapshot(),
                a.getEffectiveScorePercentage(),
                Boolean.TRUE.equals(a.getPassed()),
                profileXpDelta,
                exerciseUnlocked,
                enrollment.getCurrentCourseXp(),
                version.getTotalRequiredLessonXp(),
                enrollment.getProgressPercentage(),
                enrollment.isFinalBossUnlocked(),
                a.getSubmittedAt(),
                graded.feedback()
        );
    }

    private record ClassroomContext(Enrollment enrollment, EnrollmentCycle cycle, CourseVersion version) {
    }

    private record GradedSubmission(AssessmentAttempt attempt, List<GradedAnswerFeedback> feedback) {
    }
}
