package com.skillcraft.xp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.course.Assessment;
import com.skillcraft.course.Category;
import com.skillcraft.course.Course;
import com.skillcraft.course.CourseVersion;
import com.skillcraft.course.ExternalVideoProvider;
import com.skillcraft.course.Lesson;
import com.skillcraft.course.LessonRepository;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentCycle;
import com.skillcraft.enrollment.EnrollmentRepository;
import com.skillcraft.learning.AssessmentAttempt;
import com.skillcraft.learning.AssessmentAttemptRepository;
import com.skillcraft.learning.AttemptStatus;
import com.skillcraft.learning.LessonVideoCompletion;
import com.skillcraft.learning.LessonVideoCompletionRepository;
import com.skillcraft.notification.NotificationType;
import com.skillcraft.notification.NotificationWriter;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ProgressionRecalculationServiceTest {

    @Mock
    private LessonRepository lessonRepository;
    @Mock
    private LessonVideoCompletionRepository videoCompletionRepository;
    @Mock
    private AssessmentAttemptRepository attemptRepository;
    @Mock
    private EnrollmentRepository enrollmentRepository;
    @Mock
    private NotificationWriter notificationWriter;

    private ProgressionRecalculationService service;
    private Instant now;
    private User student;
    private Course course;
    private CourseVersion version;
    private Lesson lesson;
    private Enrollment enrollment;
    private EnrollmentCycle cycle;

    @BeforeEach
    void setUp() {
        service = new ProgressionRecalculationService(
                lessonRepository,
                videoCompletionRepository,
                attemptRepository,
                enrollmentRepository,
                notificationWriter
        );
        now = Instant.now();
        student = new User("stu@example.com", "hash", "Alex", UserRole.STUDENT, now);
        ReflectionTestUtils.setField(student, "id", 10L);
        User inst = new User("inst@example.com", "hash", "Prof", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(inst, "id", 20L);
        Category cat = new Category("web-development", "Web Dev", "Web", (short) 2, true);
        ReflectionTestUtils.setField(cat, "id", 2);

        course = new Course(inst, now);
        ReflectionTestUtils.setField(course, "id", 100L);
        course.publishInitialVersion(200L, now);

        version = new CourseVersion(course, 1, "Java 21", "Desc", cat, "Devs", (byte) 2, null, 40, now);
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
    void suspendsExerciseXpWhenCheckNotPassedPerD3() {
        Assessment ex = Assessment.lessonExercise(version, lesson, 2, now);
        AssessmentAttempt passedEx = AssessmentAttempt.submittedLessonAssessment(
                enrollment, cycle, version, ex, 1, false, 2, 2, 2, now
        );

        when(lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(200L)).thenReturn(List.of(lesson));
        when(videoCompletionRepository.findByEnrollmentCycleId(600L))
                .thenReturn(List.of(new LessonVideoCompletion(enrollment, cycle, version, lesson, now)));
        when(attemptRepository.findByEnrollmentCycleIdAndStatus(600L, AttemptStatus.SUBMITTED))
                .thenReturn(List.of(passedEx));
        when(enrollmentRepository.saveAndFlush(enrollment)).thenReturn(enrollment);

        service.recalculateActiveCourseProgress(enrollment, cycle, version, now);

        // Only Video (10 XP) counts; Exercise (20 XP) is suspended while Check is unpassed!
        assertThat(enrollment.getCurrentCourseXp()).isEqualTo(10);
        assertThat(enrollment.getProgressPercentage()).isEqualByComparingTo(new BigDecimal("25.00"));
        assertThat(enrollment.isFinalBossUnlocked()).isFalse();
        verify(notificationWriter, never()).write(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void unlocksFinalBossAt100PercentAndSendsNotificationOnce() {
        Assessment check = Assessment.lessonCheck(version, lesson, now);
        Assessment ex = Assessment.lessonExercise(version, lesson, 2, now);
        AssessmentAttempt passedCheck = AssessmentAttempt.submittedLessonAssessment(
                enrollment, cycle, version, check, 1, false, 5, 4, 5, now
        );
        AssessmentAttempt passedEx = AssessmentAttempt.submittedLessonAssessment(
                enrollment, cycle, version, ex, 1, false, 2, 2, 2, now
        );

        when(lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(200L)).thenReturn(List.of(lesson));
        when(videoCompletionRepository.findByEnrollmentCycleId(600L))
                .thenReturn(List.of(new LessonVideoCompletion(enrollment, cycle, version, lesson, now)));
        when(attemptRepository.findByEnrollmentCycleIdAndStatus(600L, AttemptStatus.SUBMITTED))
                .thenReturn(List.of(passedCheck, passedEx));
        when(enrollmentRepository.saveAndFlush(enrollment)).thenReturn(enrollment);

        service.recalculateActiveCourseProgress(enrollment, cycle, version, now);

        assertThat(enrollment.getCurrentCourseXp()).isEqualTo(40);
        assertThat(enrollment.getProgressPercentage()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(enrollment.isFinalBossUnlocked()).isTrue();
        verify(notificationWriter).write(
                eq(student), eq(NotificationType.FINAL_BOSS_UNLOCKED), any(), any(), eq("COURSE"), eq(100L), eq(now)
        );
    }
}
