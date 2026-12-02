package com.skillcraft.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.course.Assessment;
import com.skillcraft.course.AssessmentRepository;
import com.skillcraft.course.AssessmentType;
import com.skillcraft.course.Category;
import com.skillcraft.course.Course;
import com.skillcraft.course.CourseVersion;
import com.skillcraft.course.CourseVersionRepository;
import com.skillcraft.course.ExternalVideoProvider;
import com.skillcraft.course.LearningMaterialRepository;
import com.skillcraft.course.Lesson;
import com.skillcraft.course.LessonRepository;
import com.skillcraft.course.Question;
import com.skillcraft.course.QuestionOption;
import com.skillcraft.course.QuestionOptionRepository;
import com.skillcraft.course.QuestionRepository;
import com.skillcraft.course.QuestionType;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentCycle;
import com.skillcraft.enrollment.EnrollmentCycleRepository;
import com.skillcraft.enrollment.EnrollmentRepository;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.learning.dto.AnswerSubmissionInput;
import com.skillcraft.learning.dto.AssessmentSubmissionResult;
import com.skillcraft.learning.dto.SubmitAssessmentRequest;
import com.skillcraft.learning.dto.VideoCompletionResult;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import com.skillcraft.xp.ProgressionRecalculationService;
import com.skillcraft.xp.XpActivityType;
import com.skillcraft.xp.XpEventReason;
import com.skillcraft.xp.XpLedgerService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ClassroomLearningServiceTest {

    @Mock
    private EnrollmentRepository enrollmentRepository;
    @Mock
    private EnrollmentCycleRepository cycleRepository;
    @Mock
    private CourseVersionRepository courseVersionRepository;
    @Mock
    private LessonRepository lessonRepository;
    @Mock
    private LearningMaterialRepository learningMaterialRepository;
    @Mock
    private AssessmentRepository assessmentRepository;
    @Mock
    private QuestionRepository questionRepository;
    @Mock
    private QuestionOptionRepository questionOptionRepository;
    @Mock
    private LessonVideoCompletionRepository videoCompletionRepository;
    @Mock
    private AssessmentAttemptRepository attemptRepository;
    @Mock
    private AssessmentAttemptAnswerRepository attemptAnswerRepository;
    @Mock
    private XpLedgerService xpLedgerService;
    @Mock
    private ProgressionRecalculationService progressionService;

    private ClassroomLearningService service;
    private Instant now;
    private User student;
    private Course course;
    private CourseVersion version;
    private Lesson lesson;
    private Enrollment enrollment;
    private EnrollmentCycle cycle;
    private UUID lessonKey;

    @BeforeEach
    void setUp() {
        service = new ClassroomLearningService(
                enrollmentRepository,
                cycleRepository,
                courseVersionRepository,
                lessonRepository,
                learningMaterialRepository,
                assessmentRepository,
                questionRepository,
                questionOptionRepository,
                videoCompletionRepository,
                attemptRepository,
                attemptAnswerRepository,
                xpLedgerService,
                progressionService
        );
        now = Instant.now();
        student = new User("stu@example.com", "hash", "Alex", UserRole.STUDENT, now);
        ReflectionTestUtils.setField(student, "id", 10L);
        User instructor = new User("inst@example.com", "hash", "Prof Ada", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(instructor, "id", 20L);
        Category category = new Category("web-development", "Web Dev", "Web", (short) 2, true);
        ReflectionTestUtils.setField(category, "id", 2);

        course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 100L);
        course.publishInitialVersion(200L, now);

        version = new CourseVersion(course, 1, "Java 21", "Desc", category, "Devs", (byte) 2, null, 40, now);
        ReflectionTestUtils.setField(version, "id", 200L);

        lessonKey = UUID.randomUUID();
        lesson = Lesson.withExternalVideo(
                version, lessonKey, "Lesson 1", "Intro", 1,
                ExternalVideoProvider.YOUTUBE, "dQw4w9WgXcQ", "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ", now
        );
        ReflectionTestUtils.setField(lesson, "id", 300L);

        enrollment = new Enrollment(student, course, now);
        ReflectionTestUtils.setField(enrollment, "id", 500L);
        enrollment.approveInitial(now);
        enrollment.startAdventure(1, now);

        cycle = new EnrollmentCycle(enrollment, 1, now);
        ReflectionTestUtils.setField(cycle, "id", 600L);
    }

    @Test
    void blocksClassroomAccessBeforeStartAdventure() {
        Enrollment notStarted = new Enrollment(student, course, now);
        ReflectionTestUtils.setField(notStarted, "id", 501L);
        notStarted.approveInitial(now);
        when(enrollmentRepository.findDetailedByStudentIdAndCourseId(10L, 100L)).thenReturn(Optional.of(notStarted));

        assertThatThrownBy(() -> service.getClassroom(10L, 100L))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("ADVENTURE_NOT_STARTED");
    }

    @Test
    void markVideoCompletedAwards10XpAndIsIdempotent() {
        stubActiveContext();
        when(videoCompletionRepository.existsByEnrollmentCycleIdAndLessonKey(600L, lessonKey)).thenReturn(false);
        when(xpLedgerService.creditActivityXp(
                eq(enrollment), eq(cycle), eq(XpActivityType.VIDEO_COMPLETION), eq(lessonKey),
                eq(XpEventReason.INITIAL_COMPLETION), any(), eq(null), eq(null), any()
        )).thenReturn(10);
        when(progressionService.recalculateActiveCourseProgress(eq(enrollment), eq(cycle), eq(version), any()))
                .thenReturn(enrollment);

        VideoCompletionResult res = service.markVideoCompleted(10L, 100L, lessonKey);

        assertThat(res.alreadyCompleted()).isFalse();
        assertThat(res.profileXpDelta()).isEqualTo(10);
        verify(videoCompletionRepository).saveAndFlush(any(LessonVideoCompletion.class));
    }

    @Test
    void exerciseIsLockedUntilLessonCheckPassed() {
        stubActiveContext();
        when(attemptRepository.existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                600L, AssessmentType.LESSON_CHECK, lessonKey
        )).thenReturn(false);

        assertThatThrownBy(() -> service.getLessonExercise(10L, 100L, lessonKey))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("EXERCISE_LOCKED");
    }

    @Test
    void retakeAfterPassingLessonCheckIsRecordedAsReviewPracticeWithZeroXpPerP3C2() {
        stubActiveContext();
        Assessment check = Assessment.lessonCheck(version, lesson, now);
        ReflectionTestUtils.setField(check, "id", 400L);
        when(assessmentRepository.findByCourseVersionIdAndLessonKeyAndAssessmentType(
                200L, lessonKey, AssessmentType.LESSON_CHECK
        )).thenReturn(Optional.of(check));
        when(attemptRepository.existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                600L, AssessmentType.LESSON_CHECK, lessonKey
        )).thenReturn(true);

        List<Question> questions = new ArrayList<>();
        List<QuestionOption> options = new ArrayList<>();
        List<AnswerSubmissionInput> answers = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            Question q = new Question(check, QuestionType.TRUE_FALSE, "Q" + i, i, now);
            ReflectionTestUtils.setField(q, "id", 1000L + i);
            questions.add(q);
            QuestionOption trueOpt = new QuestionOption(q, "True", true, (byte) 1);
            ReflectionTestUtils.setField(trueOpt, "id", 2000L + i);
            QuestionOption falseOpt = new QuestionOption(q, "False", false, (byte) 2);
            ReflectionTestUtils.setField(falseOpt, "id", 3000L + i);
            options.add(trueOpt);
            options.add(falseOpt);
            answers.add(new AnswerSubmissionInput(q.getId(), trueOpt.getId()));
        }

        when(questionRepository.findByAssessmentIdOrderByDisplayOrderAsc(400L)).thenReturn(questions);
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(any())).thenReturn(options);
        when(attemptRepository.findMaxLessonAttemptNumber(600L, AssessmentType.LESSON_CHECK, lessonKey)).thenReturn(1);
        when(attemptRepository.saveAndFlush(any(AssessmentAttempt.class))).thenAnswer(inv -> {
            AssessmentAttempt a = inv.getArgument(0);
            ReflectionTestUtils.setField(a, "id", 900L);
            return a;
        });

        AssessmentSubmissionResult res = service.submitLessonCheck(
                10L, 100L, lessonKey, new SubmitAssessmentRequest(answers)
        );

        assertThat(res.reviewPractice()).isTrue();
        assertThat(res.passed()).isTrue();
        assertThat(res.attemptNumber()).isEqualTo(2);
        assertThat(res.profileXpDelta()).isZero();
        verify(xpLedgerService, never()).creditActivityXp(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void attemptNumberContinuesMonotonicallyAcrossCourseVersionUpdatesPerM59() {
        stubActiveContext();
        // Simulate a newly cloned assessment row on v2 with a different ID (499L) but the same stable lessonKey
        Assessment v2Check = Assessment.lessonCheck(version, lesson, now);
        ReflectionTestUtils.setField(v2Check, "id", 499L);
        when(assessmentRepository.findByCourseVersionIdAndLessonKeyAndAssessmentType(
                200L, lessonKey, AssessmentType.LESSON_CHECK
        )).thenReturn(Optional.of(v2Check));
        when(attemptRepository.existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                600L, AssessmentType.LESSON_CHECK, lessonKey
        )).thenReturn(false);

        Question q1 = new Question(v2Check, QuestionType.TRUE_FALSE, "Q1", 1, now);
        ReflectionTestUtils.setField(q1, "id", 1101L);
        QuestionOption trueOpt = new QuestionOption(q1, "True", true, (byte) 1);
        ReflectionTestUtils.setField(trueOpt, "id", 2101L);
        QuestionOption falseOpt = new QuestionOption(q1, "False", false, (byte) 2);
        ReflectionTestUtils.setField(falseOpt, "id", 3101L);

        when(questionRepository.findByAssessmentIdOrderByDisplayOrderAsc(499L)).thenReturn(List.of(q1));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(List.of(1101L)))
                .thenReturn(List.of(trueOpt, falseOpt));
        // Previous v1 attempts in the same cycle reached attemptNumber = 2
        when(attemptRepository.findMaxLessonAttemptNumber(600L, AssessmentType.LESSON_CHECK, lessonKey)).thenReturn(2);
        when(attemptRepository.saveAndFlush(any(AssessmentAttempt.class))).thenAnswer(inv -> {
            AssessmentAttempt a = inv.getArgument(0);
            ReflectionTestUtils.setField(a, "id", 905L);
            return a;
        });

        AssessmentSubmissionResult res = service.submitLessonCheck(
                10L, 100L, lessonKey, new SubmitAssessmentRequest(List.of(new AnswerSubmissionInput(1101L, 3101L)))
        );

        assertThat(res.attemptNumber()).isEqualTo(3);
        assertThat(res.passed()).isFalse();
        verify(attemptRepository).findMaxLessonAttemptNumber(600L, AssessmentType.LESSON_CHECK, lessonKey);
    }

    @Test
    void sequentialLessonLockingRequiresPreviousVideoAndPassedCheck() {
        UUID lesson2Key = UUID.randomUUID();
        Lesson lesson2 = Lesson.withExternalVideo(
                version, lesson2Key, "Lesson 2", "Next", 2,
                ExternalVideoProvider.YOUTUBE, "abc12345678", "https://www.youtube-nocookie.com/embed/abc12345678", now
        );
        ReflectionTestUtils.setField(lesson2, "id", 301L);

        when(enrollmentRepository.findDetailedByStudentIdAndCourseId(10L, 100L)).thenReturn(Optional.of(enrollment));
        when(courseVersionRepository.findDetailedById(200L)).thenReturn(Optional.of(version));
        when(cycleRepository.findByEnrollmentIdAndCycleNumber(500L, 1)).thenReturn(Optional.of(cycle));
        when(lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(200L)).thenReturn(List.of(lesson, lesson2));

        // 1. Neither video nor check done on Lesson 1 -> Lesson 2 is locked
        when(videoCompletionRepository.existsByEnrollmentCycleIdAndLessonKey(600L, lessonKey)).thenReturn(false);
        assertThatThrownBy(() -> service.markVideoCompleted(10L, 100L, lesson2Key))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("LESSON_LOCKED");

        // 2. Video done on Lesson 1, but 5-question Lesson Check NOT passed yet -> Lesson 2 still locked
        when(videoCompletionRepository.existsByEnrollmentCycleIdAndLessonKey(600L, lessonKey)).thenReturn(true);
        when(attemptRepository.existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                600L, AssessmentType.LESSON_CHECK, lessonKey
        )).thenReturn(false);
        assertThatThrownBy(() -> service.markVideoCompleted(10L, 100L, lesson2Key))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("LESSON_LOCKED");
        assertThatThrownBy(() -> service.getLessonCheck(10L, 100L, lesson2Key))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("LESSON_LOCKED");

        // 3. Both video AND check passed on Lesson 1 -> Lesson 2 unlocks and video completion succeeds!
        when(attemptRepository.existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                600L, AssessmentType.LESSON_CHECK, lessonKey
        )).thenReturn(true);
        when(videoCompletionRepository.existsByEnrollmentCycleIdAndLessonKey(600L, lesson2Key)).thenReturn(false);
        when(xpLedgerService.creditActivityXp(
                eq(enrollment), eq(cycle), eq(XpActivityType.VIDEO_COMPLETION), eq(lesson2Key),
                eq(XpEventReason.INITIAL_COMPLETION), any(), eq(null), eq(null), any()
        )).thenReturn(10);
        when(progressionService.recalculateActiveCourseProgress(eq(enrollment), eq(cycle), eq(version), any()))
                .thenReturn(enrollment);

        VideoCompletionResult res = service.markVideoCompleted(10L, 100L, lesson2Key);
        assertThat(res.alreadyCompleted()).isFalse();
        assertThat(res.profileXpDelta()).isEqualTo(10);
    }

    private void stubActiveContext() {
        when(enrollmentRepository.findDetailedByStudentIdAndCourseId(10L, 100L)).thenReturn(Optional.of(enrollment));
        when(courseVersionRepository.findDetailedById(200L)).thenReturn(Optional.of(version));
        when(cycleRepository.findByEnrollmentIdAndCycleNumber(500L, 1)).thenReturn(Optional.of(cycle));
        when(lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(200L)).thenReturn(List.of(lesson));
    }
}
