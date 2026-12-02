package com.skillcraft.gradebook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.gradebook.dto.StudentGradebookResponse;
import java.math.BigDecimal;

import com.skillcraft.course.Assessment;
import com.skillcraft.course.AssessmentType;
import com.skillcraft.course.Category;
import com.skillcraft.course.Course;
import com.skillcraft.course.CourseVersion;
import com.skillcraft.course.CourseVersionRepository;
import com.skillcraft.course.ExternalVideoProvider;
import com.skillcraft.course.Lesson;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentCycle;
import com.skillcraft.enrollment.EnrollmentCycleRepository;
import com.skillcraft.enrollment.EnrollmentRepository;
import com.skillcraft.exam.FinalBossExamService;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.gradebook.dto.EditGradeRequest;
import com.skillcraft.learning.AssessmentAttempt;
import com.skillcraft.learning.AssessmentAttemptRepository;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import com.skillcraft.user.UserRole;
import com.skillcraft.xp.ProgressionRecalculationService;
import com.skillcraft.xp.XpActivityType;
import com.skillcraft.xp.XpEventReason;
import com.skillcraft.xp.XpLedgerService;
import java.time.Instant;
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
class InstructorGradebookServiceTest {

    @Mock
    private EnrollmentRepository enrollmentRepository;
    @Mock
    private EnrollmentCycleRepository cycleRepository;
    @Mock
    private CourseVersionRepository courseVersionRepository;
    @Mock
    private AssessmentAttemptRepository attemptRepository;
    @Mock
    private GradeAuditLogRepository auditLogRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private XpLedgerService xpLedgerService;
    @Mock
    private ProgressionRecalculationService progressionService;
    @Mock
    private FinalBossExamService finalBossExamService;

    private InstructorGradebookService service;
    private Instant now;
    private User student;
    private User instructor;
    private Course course;
    private CourseVersion version;
    private Lesson lesson;
    private Enrollment enrollment;
    private EnrollmentCycle cycle;

    @BeforeEach
    void setUp() {
        service = new InstructorGradebookService(
                enrollmentRepository,
                cycleRepository,
                courseVersionRepository,
                attemptRepository,
                auditLogRepository,
                userRepository,
                xpLedgerService,
                progressionService,
                finalBossExamService
        );
        now = Instant.now();
        student = new User("stu@example.com", "hash", "Alex", UserRole.STUDENT, now);
        ReflectionTestUtils.setField(student, "id", 10L);
        instructor = new User("inst@example.com", "hash", "Prof Ada", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(instructor, "id", 20L);
        Category category = new Category("web-development", "Web Dev", "Web", (short) 2, true);
        ReflectionTestUtils.setField(category, "id", 2);

        course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 100L);
        course.publishInitialVersion(200L, now);

        version = new CourseVersion(course, 1, "Java 21", "Desc", category, "Devs", (byte) 2, null, 40, now);
        ReflectionTestUtils.setField(version, "id", 200L);

        lesson = Lesson.withExternalVideo(
                version, UUID.randomUUID(), "Lesson 1", "Intro", 1,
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
    void blocksEditingReviewPracticeAttemptPerP3C2() {
        Assessment check = Assessment.lessonCheck(version, lesson, now);
        AssessmentAttempt practice = AssessmentAttempt.submittedLessonAssessment(
                enrollment, cycle, version, check, 2, true, 5, 4, 5, now
        );
        ReflectionTestUtils.setField(practice, "id", 800L);

        when(attemptRepository.findDetailedById(800L)).thenReturn(Optional.of(practice));

        assertThatThrownBy(() -> service.editAttemptGrade(20L, 800L, new EditGradeRequest(3, "Test")))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("REVIEW_PRACTICE_NOT_EDITABLE");
    }

    @Test
    void blocksEditingGradesAfterCourseCompletionPerP3C3() {
        enrollment.completeCourse(200L, 80, 999L, now);
        Assessment check = Assessment.lessonCheck(version, lesson, now);
        AssessmentAttempt attempt = AssessmentAttempt.submittedLessonAssessment(
                enrollment, cycle, version, check, 1, false, 5, 4, 5, now
        );
        ReflectionTestUtils.setField(attempt, "id", 801L);

        when(attemptRepository.findDetailedById(801L)).thenReturn(Optional.of(attempt));

        assertThatThrownBy(() -> service.editAttemptGrade(20L, 801L, new EditGradeRequest(3, "Late edit")))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("GRADES_LOCKED_POST_COMPLETION");
    }

    @Test
    void loweringLessonCheckDeducts10XpSuspendsDependentExercise20XpAndRecalculatesPerD3() {
        Assessment check = Assessment.lessonCheck(version, lesson, now);
        ReflectionTestUtils.setField(check, "id", 400L);
        AssessmentAttempt checkAttempt = AssessmentAttempt.submittedLessonAssessment(
                enrollment, cycle, version, check, 1, false, 5, 4, 5, now
        );
        ReflectionTestUtils.setField(checkAttempt, "id", 802L);

        when(attemptRepository.findDetailedById(802L)).thenReturn(Optional.of(checkAttempt));
        when(userRepository.findById(20L)).thenReturn(Optional.of(instructor));
        when(attemptRepository.saveAndFlush(checkAttempt)).thenReturn(checkAttempt);
        when(auditLogRepository.saveAndFlush(any(GradeAuditLog.class))).thenAnswer(inv -> {
            GradeAuditLog log = inv.getArgument(0);
            ReflectionTestUtils.setField(log, "id", 700L);
            return log;
        });
        when(courseVersionRepository.findDetailedById(200L)).thenReturn(Optional.of(version));
        when(attemptRepository.existsByEnrollmentCycleIdAndAssessmentTypeAndLessonKeyAndReviewPracticeFalseAndPassedTrue(
                600L, AssessmentType.LESSON_EXERCISE, lesson.getLessonKey()
        )).thenReturn(true);

        // Reload gradebook mocks
        when(enrollmentRepository.findDetailedById(500L)).thenReturn(Optional.of(enrollment));
        when(cycleRepository.findByEnrollmentIdAndCycleNumber(500L, 1)).thenReturn(Optional.of(cycle));
        when(attemptRepository.findByEnrollmentCycleIdAndStatus(eq(600L), any())).thenReturn(List.of(checkAttempt));
        when(auditLogRepository.findByEnrollmentIdOrderByCreatedAtDesc(500L)).thenReturn(List.of());

        service.editAttemptGrade(20L, 802L, new EditGradeRequest(3, "Recounted answers"));

        assertThat(checkAttempt.getEffectiveCorrectCount()).isEqualTo(3);
        assertThat(checkAttempt.getPassed()).isFalse();
        assertThat(checkAttempt.isGradeOverridden()).isTrue();

        verify(xpLedgerService).deductActivityXp(
                eq(enrollment), eq(cycle), eq(XpActivityType.LESSON_CHECK_PASS), eq(lesson.getLessonKey()),
                eq(XpEventReason.INSTRUCTOR_GRADE_LOWER_DEDUCT), eq("grade-lower-check:700"), eq(802L), eq(700L), any()
        );
        verify(xpLedgerService).deductActivityXp(
                eq(enrollment), eq(cycle), eq(XpActivityType.LESSON_EXERCISE_PASS), eq(lesson.getLessonKey()),
                eq(XpEventReason.PREREQUISITE_LOCK_SUSPEND), eq("grade-suspend-ex:700"), eq(null), eq(700L), any()
        );
        verify(progressionService).recalculateActiveCourseProgress(eq(enrollment), eq(cycle), eq(version), any());
    }

    @Test
    void blocksRaisingFinalBossGradeToPassingWhenProgressBelow100PercentPerH2() {
        enrollment.updateActiveProgress(20, 40, now); // 50% -> finalBossUnlocked = false
        Assessment bossModel = Assessment.finalBossModel(version, (byte) 1, now);
        ReflectionTestUtils.setField(bossModel, "id", 410L);
        AssessmentAttempt bossAttempt = AssessmentAttempt.startedFinalBossAttempt(
                enrollment, cycle, version, bossModel, 1, 5, new BigDecimal("70.00"), now
        );
        bossAttempt.submitFinalBoss(2, now); // 40% -> failed
        ReflectionTestUtils.setField(bossAttempt, "id", 810L);

        when(attemptRepository.findDetailedById(810L)).thenReturn(Optional.of(bossAttempt));
        when(userRepository.findById(20L)).thenReturn(Optional.of(instructor));
        when(attemptRepository.saveAndFlush(bossAttempt)).thenReturn(bossAttempt);
        when(auditLogRepository.saveAndFlush(any(GradeAuditLog.class))).thenAnswer(inv -> {
            GradeAuditLog log = inv.getArgument(0);
            ReflectionTestUtils.setField(log, "id", 710L);
            return log;
        });
        when(courseVersionRepository.findDetailedById(200L)).thenReturn(Optional.of(version));

        assertThatThrownBy(() -> service.editAttemptGrade(20L, 810L, new EditGradeRequest(4, "Manual override")))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("FINAL_BOSS_LOCKED");

        verify(finalBossExamService, never()).finalizeCourseCompletion(
                any(), any(), any(), any(), any(), any(), any()
        );
    }

    @Test
    void marksAttemptsNotEditableForUnenrolledStudentInGradebook() {
        enrollment.unenroll(now);
        Assessment check = Assessment.lessonCheck(version, lesson, now);
        ReflectionTestUtils.setField(check, "id", 400L);
        AssessmentAttempt checkAttempt = AssessmentAttempt.submittedLessonAssessment(
                enrollment, cycle, version, check, 1, false, 5, 4, 5, now
        );
        ReflectionTestUtils.setField(checkAttempt, "id", 811L);

        when(enrollmentRepository.findDetailedById(500L)).thenReturn(Optional.of(enrollment));
        when(cycleRepository.findByEnrollmentIdAndCycleNumber(500L, 1)).thenReturn(Optional.of(cycle));
        when(attemptRepository.findByEnrollmentCycleIdAndStatus(eq(600L), any())).thenReturn(List.of(checkAttempt));
        when(auditLogRepository.findByEnrollmentIdOrderByCreatedAtDesc(500L)).thenReturn(List.of());

        StudentGradebookResponse gradebook = service.getStudentGradebook(20L, 100L, 500L);

        assertThat(gradebook.activeCycleAttempts()).hasSize(1);
        assertThat(gradebook.activeCycleAttempts().getFirst().editable()).isFalse();
    }
}
