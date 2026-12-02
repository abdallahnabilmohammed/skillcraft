package com.skillcraft.exam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.course.Assessment;
import com.skillcraft.course.AssessmentRepository;
import com.skillcraft.course.AssessmentType;
import com.skillcraft.course.Category;
import com.skillcraft.course.Course;
import com.skillcraft.course.CourseVersion;
import com.skillcraft.course.CourseVersionRepository;
import com.skillcraft.course.FinalBossConfig;
import com.skillcraft.course.FinalBossConfigRepository;
import com.skillcraft.course.Question;
import com.skillcraft.course.QuestionOption;
import com.skillcraft.course.QuestionOptionRepository;
import com.skillcraft.course.QuestionRepository;
import com.skillcraft.course.QuestionType;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentCycle;
import com.skillcraft.enrollment.EnrollmentCycleRepository;
import com.skillcraft.enrollment.EnrollmentCycleStatus;
import com.skillcraft.enrollment.EnrollmentRepository;
import com.skillcraft.enrollment.EnrollmentStatus;
import com.skillcraft.exam.dto.FinalBossAttemptView;
import com.skillcraft.exam.dto.FinalBossSubmissionResult;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.learning.AssessmentAttempt;
import com.skillcraft.learning.AssessmentAttemptAnswerRepository;
import com.skillcraft.learning.AssessmentAttemptRepository;
import com.skillcraft.learning.AttemptStatus;
import com.skillcraft.learning.dto.AnswerSubmissionInput;
import com.skillcraft.learning.dto.SubmitAssessmentRequest;
import com.skillcraft.user.StudentProfile;
import com.skillcraft.user.StudentProfileRepository;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import com.skillcraft.xp.XpActivityType;
import com.skillcraft.xp.XpEventReason;
import com.skillcraft.xp.XpLedgerService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FinalBossExamServiceTest {

    @Mock
    private EnrollmentRepository enrollmentRepository;
    @Mock
    private EnrollmentCycleRepository cycleRepository;
    @Mock
    private CourseVersionRepository courseVersionRepository;
    @Mock
    private FinalBossConfigRepository finalBossConfigRepository;
    @Mock
    private AssessmentRepository assessmentRepository;
    @Mock
    private QuestionRepository questionRepository;
    @Mock
    private QuestionOptionRepository questionOptionRepository;
    @Mock
    private AssessmentAttemptRepository attemptRepository;
    @Mock
    private AssessmentAttemptAnswerRepository attemptAnswerRepository;
    @Mock
    private StudentProfileRepository studentProfileRepository;
    @Mock
    private XpLedgerService xpLedgerService;

    private FinalBossExamService service;
    private Instant now;
    private User student;
    private StudentProfile profile;
    private Course course;
    private CourseVersion version;
    private Enrollment enrollment;
    private EnrollmentCycle cycle;

    @BeforeEach
    void setUp() {
        service = new FinalBossExamService(
                enrollmentRepository,
                cycleRepository,
                courseVersionRepository,
                finalBossConfigRepository,
                assessmentRepository,
                questionRepository,
                questionOptionRepository,
                attemptRepository,
                attemptAnswerRepository,
                studentProfileRepository,
                xpLedgerService
        );
        now = Instant.now();
        student = new User("stu@example.com", "hash", "Alex", UserRole.STUDENT, now);
        ReflectionTestUtils.setField(student, "id", 10L);
        profile = new StudentProfile(student, now);
        ReflectionTestUtils.setField(profile, "userId", 10L);
        profile.adjustCumulativeXp(40L, now);

        User inst = new User("inst@example.com", "hash", "Prof", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(inst, "id", 20L);
        Category category = new Category("web-development", "Web Dev", "Web", (short) 2, true);
        ReflectionTestUtils.setField(category, "id", 2);

        course = new Course(inst, now);
        ReflectionTestUtils.setField(course, "id", 100L);
        course.publishInitialVersion(200L, now);

        version = new CourseVersion(course, 1, "Java 21", "Desc", category, "Devs", (byte) 2, null, 40, now);
        ReflectionTestUtils.setField(version, "id", 200L);

        enrollment = new Enrollment(student, course, now);
        ReflectionTestUtils.setField(enrollment, "id", 500L);
        enrollment.approveInitial(now);
        enrollment.startAdventure(1, now);
        enrollment.updateActiveProgress(40, 40, now); // 100% -> finalBossUnlocked = true

        cycle = new EnrollmentCycle(enrollment, 1, now);
        ReflectionTestUtils.setField(cycle, "id", 600L);
    }

    @Test
    void blocksStartWhenFinalBossIsLocked() {
        enrollment.updateActiveProgress(20, 40, now); // 50% -> locked
        when(enrollmentRepository.findDetailedByStudentIdAndCourseId(10L, 100L)).thenReturn(Optional.of(enrollment));

        assertThatThrownBy(() -> service.startOrResumeAttempt(10L, 100L))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("FINAL_BOSS_LOCKED");
    }

    @Test
    void startAttemptDrawsOnlyRemainingUnusedModelSlot() {
        cycle.claimModelSlot((byte) 1);
        cycle.claimModelSlot((byte) 3); // only slot 2 remains!

        FinalBossConfig config = new FinalBossConfig(version, 1, new BigDecimal("70.00"), now);
        Assessment model2 = Assessment.finalBossModel(version, (byte) 2, now);
        ReflectionTestUtils.setField(model2, "id", 402L);
        Question q1 = new Question(model2, QuestionType.TRUE_FALSE, "Boss Q1", 1, now);
        ReflectionTestUtils.setField(q1, "id", 1001L);
        QuestionOption o1 = new QuestionOption(q1, "True", true, (byte) 1);
        ReflectionTestUtils.setField(o1, "id", 2001L);
        QuestionOption o2 = new QuestionOption(q1, "False", false, (byte) 2);
        ReflectionTestUtils.setField(o2, "id", 2002L);

        when(enrollmentRepository.findDetailedByStudentIdAndCourseId(10L, 100L)).thenReturn(Optional.of(enrollment));
        when(courseVersionRepository.findDetailedById(200L)).thenReturn(Optional.of(version));
        when(finalBossConfigRepository.findById(200L)).thenReturn(Optional.of(config));
        when(cycleRepository.findByEnrollmentIdAndCycleNumber(500L, 1)).thenReturn(Optional.of(cycle));
        when(attemptRepository.findByEnrollmentCycleIdAndAssessmentTypeAndStatus(
                600L, AssessmentType.FINAL_BOSS_MODEL, AttemptStatus.IN_PROGRESS
        )).thenReturn(Optional.empty());
        when(assessmentRepository.findByCourseVersionIdAndAssessmentTypeAndModelSlot(
                200L, AssessmentType.FINAL_BOSS_MODEL, (byte) 2
        )).thenReturn(Optional.of(model2));
        when(questionRepository.findByAssessmentIdOrderByDisplayOrderAsc(402L)).thenReturn(List.of(q1));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(List.of(1001L)))
                .thenReturn(List.of(o1, o2));
        when(attemptRepository.saveAndFlush(any(AssessmentAttempt.class))).thenAnswer(inv -> {
            AssessmentAttempt a = inv.getArgument(0);
            ReflectionTestUtils.setField(a, "id", 901L);
            return a;
        });

        FinalBossAttemptView view = service.startOrResumeAttempt(10L, 100L);

        assertThat(view.attemptNumber()).isEqualTo(3);
        assertThat(view.attemptsRemainingAfterThis()).isZero();
        assertThat(cycle.isUsedModelSlot2()).isTrue();
        assertThat(cycle.getFinalBossAttemptsUsed()).isEqualTo((byte) 3);
    }

    @Test
    void passingFinalBossCompletesCourseAwards40XpBonusLocksGradesAndIncrementsLevel() {
        cycle.claimModelSlot((byte) 1);
        Assessment model1 = Assessment.finalBossModel(version, (byte) 1, now);
        ReflectionTestUtils.setField(model1, "id", 401L);
        Question q1 = new Question(model1, QuestionType.TRUE_FALSE, "Boss Q1", 1, now);
        ReflectionTestUtils.setField(q1, "id", 1001L);
        QuestionOption right = new QuestionOption(q1, "True", true, (byte) 1);
        ReflectionTestUtils.setField(right, "id", 2001L);
        QuestionOption wrong = new QuestionOption(q1, "False", false, (byte) 2);
        ReflectionTestUtils.setField(wrong, "id", 2002L);

        AssessmentAttempt attempt = AssessmentAttempt.startedFinalBossAttempt(
                enrollment, cycle, version, model1, 1, 1, new BigDecimal("70.00"), now
        );
        ReflectionTestUtils.setField(attempt, "id", 900L);

        when(attemptRepository.findDetailedById(900L)).thenReturn(Optional.of(attempt));
        when(questionRepository.findByAssessmentIdOrderByDisplayOrderAsc(401L)).thenReturn(List.of(q1));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(List.of(1001L)))
                .thenReturn(List.of(right, wrong));
        when(attemptRepository.saveAndFlush(attempt)).thenReturn(attempt);
        when(xpLedgerService.creditActivityXp(
                eq(enrollment), eq(cycle), eq(XpActivityType.FINAL_BOSS_BONUS), eq(null),
                eq(XpEventReason.INITIAL_COMPLETION), eq("boss-bonus:900"), eq(900L), eq(null), any()
        )).thenAnswer(inv -> {
            profile.adjustCumulativeXp(40L, now);
            return 40;
        });
        when(studentProfileRepository.findById(10L)).thenReturn(Optional.of(profile));

        FinalBossSubmissionResult res = service.submitAttempt(
                10L, 100L, 900L, new SubmitAssessmentRequest(List.of(new AnswerSubmissionInput(1001L, 2001L)))
        );

        assertThat(res.passed()).isTrue();
        assertThat(res.courseCompleted()).isTrue();
        assertThat(res.finalBossBonusXpAwarded()).isEqualTo(40);
        assertThat(res.updatedProfileLevel()).isEqualTo(1);
        assertThat(res.updatedCumulativeXp()).isEqualTo(80L);
        assertThat(enrollment.getStatus()).isEqualTo(EnrollmentStatus.COMPLETED);
        assertThat(enrollment.isGradesLocked()).isTrue();
        assertThat(enrollment.isFinalBossUnlocked()).isFalse();
        assertThat(enrollment.getCompletedCourseXp()).isEqualTo(80);
        assertThat(cycle.getStatus()).isEqualTo(EnrollmentCycleStatus.PASSED);
    }

    @Test
    void thirdFinalBossFailureResetsCycleToCycle2AndPreservesCumulativeProfileXp() {
        cycle.claimModelSlot((byte) 1);
        cycle.claimModelSlot((byte) 2);
        cycle.claimModelSlot((byte) 3);
        Assessment model3 = Assessment.finalBossModel(version, (byte) 3, now);
        ReflectionTestUtils.setField(model3, "id", 403L);
        Question q1 = new Question(model3, QuestionType.TRUE_FALSE, "Hard Boss Q", 1, now);
        ReflectionTestUtils.setField(q1, "id", 1001L);
        QuestionOption right = new QuestionOption(q1, "True", true, (byte) 1);
        ReflectionTestUtils.setField(right, "id", 2001L);
        QuestionOption wrong = new QuestionOption(q1, "False", false, (byte) 2);
        ReflectionTestUtils.setField(wrong, "id", 2002L);

        AssessmentAttempt attempt3 = AssessmentAttempt.startedFinalBossAttempt(
                enrollment, cycle, version, model3, 3, 1, new BigDecimal("70.00"), now
        );
        ReflectionTestUtils.setField(attempt3, "id", 903L);

        when(attemptRepository.findDetailedById(903L)).thenReturn(Optional.of(attempt3));
        when(questionRepository.findByAssessmentIdOrderByDisplayOrderAsc(403L)).thenReturn(List.of(q1));
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(List.of(1001L)))
                .thenReturn(List.of(right, wrong));
        when(attemptRepository.saveAndFlush(attempt3)).thenReturn(attempt3);
        when(studentProfileRepository.findById(10L)).thenReturn(Optional.of(profile));

        FinalBossSubmissionResult res = service.submitAttempt(
                10L, 100L, 903L, new SubmitAssessmentRequest(List.of(new AnswerSubmissionInput(1001L, 2002L)))
        );

        assertThat(res.passed()).isFalse();
        assertThat(res.cycleResetTriggered()).isTrue();
        assertThat(res.nextCycleNumber()).isEqualTo(2);
        assertThat(res.incorrectAnswers()).hasSize(1);
        assertThat(res.incorrectAnswers().get(0).questionText()).isEqualTo("Hard Boss Q");
        assertThat(cycle.getStatus()).isEqualTo(EnrollmentCycleStatus.FAILED_RESET);
        assertThat(enrollment.getActiveCycleNumber()).isEqualTo(2);
        assertThat(enrollment.getCurrentCourseXp()).isZero();
        assertThat(enrollment.isFinalBossUnlocked()).isFalse();
        assertThat(profile.getCumulativeXp()).isEqualTo(40L); // Preserved!
        verify(cycleRepository, times(2)).saveAndFlush(any(EnrollmentCycle.class));
    }

    @Test
    void blocksSubmitWhenProgressDroppedBelow100PercentAfterAttemptStartedPerH2() {
        cycle.claimModelSlot((byte) 1);
        Assessment model1 = Assessment.finalBossModel(version, (byte) 1, now);
        ReflectionTestUtils.setField(model1, "id", 401L);
        AssessmentAttempt attempt = AssessmentAttempt.startedFinalBossAttempt(
                enrollment, cycle, version, model1, 1, 1, new BigDecimal("70.00"), now
        );
        ReflectionTestUtils.setField(attempt, "id", 905L);

        // Progress drops below 100% (e.g., instructor lowered a grade or v2 added a lesson)
        enrollment.updateActiveProgress(20, 40, now);
        assertThat(enrollment.isFinalBossUnlocked()).isFalse();

        when(attemptRepository.findDetailedById(905L)).thenReturn(Optional.of(attempt));

        assertThatThrownBy(() -> service.submitAttempt(
                10L, 100L, 905L, new SubmitAssessmentRequest(List.of(new AnswerSubmissionInput(1001L, 2001L)))
        ))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("FINAL_BOSS_LOCKED");
    }

    @Test
    void profileLevelCapsAt21WhileCompletedCourseCountContinuesGrowingPerD8() {
        for (int i = 1; i <= 25; i++) {
            profile.recordCompletedCourse(now);
        }
        assertThat(profile.getCompletedCoursesCount()).isEqualTo(25);
        assertThat(profile.getProfileLevel()).isEqualTo((byte) 21);
    }
}
