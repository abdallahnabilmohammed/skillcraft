package com.skillcraft.rating;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.skillcraft.course.Course;
import com.skillcraft.course.CourseRepository;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentRepository;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.notification.Notification;
import com.skillcraft.notification.NotificationInboxService;
import com.skillcraft.notification.NotificationRepository;
import com.skillcraft.notification.NotificationType;
import com.skillcraft.notification.dto.MarkAllReadResponse;
import com.skillcraft.notification.dto.NotificationResponse;
import com.skillcraft.rating.dto.CourseRatingResponse;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CourseRatingAndNotificationTest {

    @Mock
    private CourseRatingRepository ratingRepository;
    @Mock
    private EnrollmentRepository enrollmentRepository;
    @Mock
    private CourseRepository courseRepository;
    @Mock
    private NotificationRepository notificationRepository;

    private CourseRatingService ratingService;
    private NotificationInboxService inboxService;
    private Instant now;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        ratingService = new CourseRatingService(ratingRepository, enrollmentRepository, courseRepository);
        inboxService = new NotificationInboxService(notificationRepository);
        now = Instant.now();
        student = new User("stu@example.com", "hash", "Alex", UserRole.STUDENT, now);
        ReflectionTestUtils.setField(student, "id", 10L);
        User inst = new User("inst@example.com", "hash", "Prof", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(inst, "id", 20L);
        course = new Course(inst, now);
        ReflectionTestUtils.setField(course, "id", 100L);
        course.publishInitialVersion(200L, now);
    }

    @Test
    void blocksRatingBeforeCourseCompletionPerFrRate01() {
        Enrollment inProgress = new Enrollment(student, course, now);
        ReflectionTestUtils.setField(inProgress, "id", 500L);
        inProgress.approveInitial(now);
        inProgress.startAdventure(1, now);

        when(enrollmentRepository.findDetailedByStudentIdAndCourseId(10L, 100L)).thenReturn(Optional.of(inProgress));

        assertThatThrownBy(() -> ratingService.submitRating(10L, 100L, 9))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("COURSE_NOT_COMPLETED");
    }

    @Test
    void blocksDuplicateRatingPerFrRate04() {
        Enrollment completed = new Enrollment(student, course, now);
        ReflectionTestUtils.setField(completed, "id", 500L);
        completed.approveInitial(now);
        completed.startAdventure(1, now);
        completed.completeCourse(200L, 80, 900L, now);

        when(enrollmentRepository.findDetailedByStudentIdAndCourseId(10L, 100L)).thenReturn(Optional.of(completed));
        when(ratingRepository.existsByStudentIdAndCourseId(10L, 100L)).thenReturn(true);

        assertThatThrownBy(() -> ratingService.submitRating(10L, 100L, 8))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("COURSE_ALREADY_RATED");
    }

    @Test
    void submitsValidRatingAndUpdatesCourseAverageAndCount() {
        Enrollment completed = new Enrollment(student, course, now);
        ReflectionTestUtils.setField(completed, "id", 500L);
        completed.approveInitial(now);
        completed.startAdventure(1, now);
        completed.completeCourse(200L, 80, 900L, now);

        when(enrollmentRepository.findDetailedByStudentIdAndCourseId(10L, 100L)).thenReturn(Optional.of(completed));
        when(ratingRepository.existsByStudentIdAndCourseId(10L, 100L)).thenReturn(false);
        when(ratingRepository.saveAndFlush(any(CourseRating.class))).thenAnswer(inv -> {
            CourseRating r = inv.getArgument(0);
            ReflectionTestUtils.setField(r, "id", 700L);
            return r;
        });
        when(ratingRepository.countByCourseId(100L)).thenReturn(3L);
        when(ratingRepository.sumRatingsByCourseId(100L)).thenReturn(26L); // 26 / 3 = 8.67

        CourseRatingResponse resp = ratingService.submitRating(10L, 100L, 9);

        assertThat(resp.rating()).isEqualTo(9);
        assertThat(resp.courseRatingCount()).isEqualTo(3);
        assertThat(resp.courseAverageRating()).isEqualByComparingTo(new BigDecimal("8.67"));
        assertThat(course.getAverageRating()).isEqualByComparingTo(new BigDecimal("8.67"));
        assertThat(course.getRatingCount()).isEqualTo(3);
    }

    @Test
    void marksSingleAndAllNotificationsAsRead() {
        Notification notif = new Notification(
                student, NotificationType.FINAL_BOSS_UNLOCKED, "Unlocked", "Boss ready", "COURSE", 100L, now
        );
        ReflectionTestUtils.setField(notif, "id", 42L);
        when(notificationRepository.findByIdAndRecipientId(42L, 10L)).thenReturn(Optional.of(notif));
        when(notificationRepository.save(notif)).thenReturn(notif);
        when(notificationRepository.markAllReadByRecipientId(any(), any())).thenReturn(4);

        NotificationResponse readResp = inboxService.markAsRead(10L, 42L);
        assertThat(readResp.read()).isTrue();
        assertThat(readResp.readAt()).isNotNull();

        MarkAllReadResponse allResp = inboxService.markAllAsRead(10L);
        assertThat(allResp.updatedCount()).isEqualTo(4);
    }
}
