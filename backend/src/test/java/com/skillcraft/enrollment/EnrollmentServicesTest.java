package com.skillcraft.enrollment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.course.Category;
import com.skillcraft.course.Course;
import com.skillcraft.course.CourseRepository;
import com.skillcraft.course.CourseVersion;
import com.skillcraft.course.CourseVersionRepository;
import com.skillcraft.enrollment.dto.StudentEnrollmentResponse;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.notification.NotificationType;
import com.skillcraft.notification.NotificationWriter;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import com.skillcraft.user.UserRole;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EnrollmentServicesTest {

    @Mock
    private EnrollmentRepository enrollmentRepository;
    @Mock
    private EnrollmentRequestHistoryRepository historyRepository;
    @Mock
    private EnrollmentCycleRepository cycleRepository;
    @Mock
    private CourseRepository courseRepository;
    @Mock
    private CourseVersionRepository courseVersionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationWriter notificationWriter;

    private StudentEnrollmentService studentService;
    private InstructorEnrollmentService instructorService;
    private Instant now;
    private User student;
    private User instructor;
    private Course course;
    private CourseVersion liveVersion;

    @BeforeEach
    void setUp() {
        studentService = new StudentEnrollmentService(
                enrollmentRepository,
                historyRepository,
                cycleRepository,
                courseVersionRepository,
                userRepository,
                notificationWriter
        );
        instructorService = new InstructorEnrollmentService(
                enrollmentRepository,
                historyRepository,
                courseRepository,
                courseVersionRepository,
                userRepository,
                notificationWriter
        );
        now = Instant.now();
        student = new User("student@example.com", "hash", "Alex Learner", UserRole.STUDENT, now);
        ReflectionTestUtils.setField(student, "id", 10L);
        instructor = new User("inst@example.com", "hash", "Prof Ada", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(instructor, "id", 20L);
        Category category = new Category("web-development", "Web Development", "Web dev", (short) 2, true);
        ReflectionTestUtils.setField(category, "id", 2);

        course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 100L);
        course.publishInitialVersion(200L, now);

        liveVersion = new CourseVersion(
                course, 1, "Spring Boot 4", "Desc", category, "Devs", (byte) 3, null, 80, now
        );
        ReflectionTestUtils.setField(liveVersion, "id", 200L);
    }

    @Test
    void requestEnrollmentCreatesPendingRecordAndNotifiesInstructor() {
        when(courseVersionRepository.findPublishedDetailByCourseId(100L)).thenReturn(Optional.of(liveVersion));
        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(enrollmentRepository.findDetailedByStudentIdAndCourseId(10L, 100L)).thenReturn(Optional.empty());
        when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(inv -> {
            Enrollment e = inv.getArgument(0);
            ReflectionTestUtils.setField(e, "id", 500L);
            return e;
        });

        StudentEnrollmentResponse resp = studentService.requestEnrollment(10L, 100L);

        assertThat(resp.status()).isEqualTo(EnrollmentStatus.PENDING);
        assertThat(resp.hasStarted()).isFalse();
        assertThat(resp.activeCycleNumber()).isNull();
        verify(historyRepository).save(any(EnrollmentRequestHistory.class));
        verify(notificationWriter).write(eq(instructor), eq(NotificationType.ENROLLMENT_REQUESTED), any(), any(), eq("ENROLLMENT"), eq(500L), any());
    }

    @Test
    void startAdventureCreatesCycle1BeforeUpdatingEnrollmentPerDecision5() {
        Enrollment enrollment = new Enrollment(student, course, now);
        ReflectionTestUtils.setField(enrollment, "id", 500L);
        enrollment.approveInitial(now);

        when(enrollmentRepository.findDetailedByStudentIdAndCourseId(10L, 100L)).thenReturn(Optional.of(enrollment));
        when(enrollmentRepository.saveAndFlush(enrollment)).thenReturn(enrollment);
        when(courseVersionRepository.findDetailedById(200L)).thenReturn(Optional.of(liveVersion));

        StudentEnrollmentResponse resp = studentService.startAdventure(10L, 100L);

        assertThat(resp.status()).isEqualTo(EnrollmentStatus.IN_PROGRESS);
        assertThat(resp.hasStarted()).isTrue();
        assertThat(resp.activeCycleNumber()).isEqualTo(1);

        InOrder order = inOrder(cycleRepository, enrollmentRepository);
        order.verify(cycleRepository).saveAndFlush(any(EnrollmentCycle.class));
        order.verify(enrollmentRepository).saveAndFlush(enrollment);
    }

    @Test
    void unenrollBlocksCompletedTerminalEnrollmentPerP3C3() {
        Enrollment completed = new Enrollment(student, course, now);
        ReflectionTestUtils.setField(completed, "id", 501L);
        ReflectionTestUtils.setField(completed, "status", EnrollmentStatus.COMPLETED);

        when(enrollmentRepository.findDetailedByStudentIdAndCourseId(10L, 100L)).thenReturn(Optional.of(completed));

        assertThatThrownBy(() -> studentService.unenroll(10L, 100L))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("ENROLLMENT_COMPLETED_TERMINAL");
    }

    @Test
    void approvingReturningStudentRestoresInProgressAndRecalculatesProgressPerFrEnr08() {
        Enrollment returning = new Enrollment(student, course, now);
        ReflectionTestUtils.setField(returning, "id", 502L);
        returning.startAdventure(1, now);
        ReflectionTestUtils.setField(returning, "currentCourseXp", 40);
        returning.unenroll(now);
        returning.markPendingRequest(now);

        when(enrollmentRepository.findDetailedById(502L)).thenReturn(Optional.of(returning));
        when(courseVersionRepository.findDetailedById(200L)).thenReturn(Optional.of(liveVersion)); // 80 XP total
        when(userRepository.findById(20L)).thenReturn(Optional.of(instructor));

        instructorService.approveEnrollmentRequest(20L, 502L);

        assertThat(returning.getStatus()).isEqualTo(EnrollmentStatus.IN_PROGRESS);
        assertThat(returning.getCurrentCourseXp()).isEqualTo(40);
        assertThat(returning.getProgressPercentage()).isEqualByComparingTo(new BigDecimal("50.00"));
        assertThat(returning.isFinalBossUnlocked()).isFalse();
        verify(notificationWriter).write(eq(student), eq(NotificationType.ENROLLMENT_APPROVED), any(), any(), eq("ENROLLMENT"), eq(502L), any());
    }

    @Test
    void instructorCannotApproveEnrollmentForUnpublishedCourse() {
        course.unpublish(now);
        Enrollment pending = new Enrollment(student, course, now);
        ReflectionTestUtils.setField(pending, "id", 503L);

        when(enrollmentRepository.findDetailedById(503L)).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> instructorService.approveEnrollmentRequest(20L, 503L))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("COURSE_NOT_PUBLISHED");
    }
}
