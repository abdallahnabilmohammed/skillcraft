package com.skillcraft.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.media.MediaCategory;
import com.skillcraft.media.MediaFile;
import com.skillcraft.media.MediaFileRepository;
import com.skillcraft.media.MediaService;
import com.skillcraft.media.StorageProviderType;
import com.skillcraft.notification.AuthEmailEvent;
import com.skillcraft.notification.NotificationType;
import com.skillcraft.notification.NotificationWriter;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import com.skillcraft.user.UserRole;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CourseWorkflowServicesTest {

    @Mock
    private CourseRepository courseRepository;
    @Mock
    private CourseVersionRepository courseVersionRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private LessonRepository lessonRepository;
    @Mock
    private LearningMaterialRepository learningMaterialRepository;
    @Mock
    private FinalBossConfigRepository finalBossConfigRepository;
    @Mock
    private AssessmentRepository assessmentRepository;
    @Mock
    private QuestionRepository questionRepository;
    @Mock
    private QuestionOptionRepository questionOptionRepository;
    @Mock
    private MediaFileRepository mediaFileRepository;
    @Mock
    private MediaService mediaService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private CourseSubmissionValidator submissionValidator;
    @Mock
    private CourseVersionSnapshotService snapshotService;
    @Mock
    private CourseLifecycleCascadeService cascadeService;
    @Mock
    private NotificationWriter notificationWriter;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private InstructorCourseService instructorCourseService;
    private AdminCourseApprovalService adminApprovalService;
    private Instant now;
    private User instructor;
    private User admin;
    private Category category;
    private MediaFile coverImage;

    @BeforeEach
    void setUp() {
        instructorCourseService = new InstructorCourseService(
                courseRepository,
                courseVersionRepository,
                categoryRepository,
                lessonRepository,
                learningMaterialRepository,
                finalBossConfigRepository,
                assessmentRepository,
                questionRepository,
                questionOptionRepository,
                mediaFileRepository,
                mediaService,
                userRepository,
                new ExternalVideoUrlParser(),
                submissionValidator,
                snapshotService,
                cascadeService
        );
        adminApprovalService = new AdminCourseApprovalService(
                courseRepository,
                courseVersionRepository,
                lessonRepository,
                userRepository,
                submissionValidator,
                snapshotService,
                cascadeService,
                notificationWriter,
                eventPublisher
        );
        now = Instant.now();
        instructor = new User("inst@example.com", "hash", "Prof Ada", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(instructor, "id", 10L);
        admin = new User("admin@skillcraft.local", "hash", "Admin", UserRole.ADMIN, now);
        ReflectionTestUtils.setField(admin, "id", 1L);
        category = new Category("web-development", "Web Development", "Web dev", (short) 2, true);
        ReflectionTestUtils.setField(category, "id", 2);
        coverImage = new MediaFile(
                UUID.randomUUID(), StorageProviderType.LOCAL, "course_image/c.png",
                MediaCategory.COURSE_IMAGE, "c.png", "image/png", "png", 1000L,
                "b".repeat(64), instructor, now
        );
        ReflectionTestUtils.setField(coverImage, "id", 50L);
    }

    @Test
    void blocksDeletingEverPublishedCoursePerP3C4() {
        Course course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 5L);
        course.publishInitialVersion(101L, now);

        when(courseRepository.findWithInstructorById(5L)).thenReturn(Optional.of(course));

        assertThatThrownBy(() -> instructorCourseService.deleteDraftCourse(10L, 5L))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("COURSE_DELETION_FORBIDDEN");
    }

    @Test
    void blocksDeletingSubmittedPendingDraftCoursePerP3C4() {
        Course course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 5L);
        CourseVersion pending = new CourseVersion(
                course, 1, "Spring Boot", "Desc", category, "Devs", (byte) 3, coverImage, 40, now
        );
        ReflectionTestUtils.setField(pending, "id", 101L);
        pending.submitForApproval(40, now);

        when(courseRepository.findWithInstructorById(5L)).thenReturn(Optional.of(course));
        when(courseVersionRepository.findByCourseIdOrderByVersionNumberDesc(5L)).thenReturn(List.of(pending));

        assertThatThrownBy(() -> instructorCourseService.deleteDraftCourse(10L, 5L))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("COURSE_DELETION_FORBIDDEN");
    }

    @Test
    void unpublishCourseTransitionsStateAndTriggersPendingEnrollmentCascade() {
        Course course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 7L);
        course.publishInitialVersion(70L, now);
        CourseVersion live = new CourseVersion(
                course, 1, "SQL Mastery", "Desc", category, "Devs", (byte) 3, coverImage, 80, now
        );
        ReflectionTestUtils.setField(live, "id", 70L);

        when(courseRepository.findWithInstructorById(7L)).thenReturn(Optional.of(course));
        when(courseVersionRepository.findDetailedById(70L)).thenReturn(Optional.of(live));

        instructorCourseService.unpublishCourse(10L, 7L);

        assertThat(course.getPublicationStatus()).isEqualTo(CoursePublicationStatus.UNPUBLISHED);
        assertThat(course.getUnpublishedAt()).isNotNull();
        verify(cascadeService).autoRejectPendingEnrollmentsOnUnpublish(eq(7L), eq(10L), eq("SQL Mastery"), any(Instant.class));
    }

    @Test
    void adminApproveV2ArchivesV1MigratesIncompleteStudentsAndNotifiesInstructor() {
        Course course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 9L);
        course.publishInitialVersion(91L, now);

        CourseVersion v1 = new CourseVersion(
                course, 1, "Java Basics", "Desc", category, "All", (byte) 1, coverImage, 40, now
        );
        ReflectionTestUtils.setField(v1, "id", 91L);
        v1.submitForApproval(40, now);
        v1.approve(admin, 40, now);

        CourseVersion v2 = new CourseVersion(
                course, 2, "Java Basics Updated", "Desc 2", category, "All", (byte) 1, coverImage, 80, now
        );
        ReflectionTestUtils.setField(v2, "id", 92L);
        v2.submitForApproval(80, now);

        when(courseVersionRepository.findDetailedById(92L)).thenReturn(Optional.of(v2));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(submissionValidator.validateForSubmissionOrApproval(v2)).thenReturn(80);
        when(courseVersionRepository.findByCourseIdAndApprovalStatus(9L, CourseVersionApprovalStatus.APPROVED_PUBLISHED))
                .thenReturn(Optional.of(v1));

        adminApprovalService.approveSubmission(92L, 1L);

        assertThat(v1.getApprovalStatus()).isEqualTo(CourseVersionApprovalStatus.ARCHIVED_PUBLISHED);
        assertThat(v2.getApprovalStatus()).isEqualTo(CourseVersionApprovalStatus.APPROVED_PUBLISHED);
        assertThat(course.getCurrentPublishedVersionId()).isEqualTo(92L);
        verify(cascadeService).migrateIncompleteEnrollmentsOnVersionUpdate(eq(9L), eq("Java Basics Updated"), eq(80), any(Instant.class));
        verify(notificationWriter).write(eq(instructor), eq(NotificationType.COURSE_APPROVED), any(), any(), eq("COURSE"), eq(9L), any());
        verify(eventPublisher).publishEvent(any(AuthEmailEvent.class));
    }

    @Test
    void adminRejectSubmissionRecordsReasonAndNotifiesInstructor() {
        Course course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 11L);
        CourseVersion v1 = new CourseVersion(
                course, 1, "Algorithms", "Desc", category, "CS", (byte) 4, coverImage, 40, now
        );
        ReflectionTestUtils.setField(v1, "id", 111L);
        v1.submitForApproval(40, now);

        when(courseVersionRepository.findDetailedById(111L)).thenReturn(Optional.of(v1));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        adminApprovalService.rejectSubmission(111L, 1L, "Audio quality in Lesson 1 needs improvement.");

        assertThat(v1.getApprovalStatus()).isEqualTo(CourseVersionApprovalStatus.REJECTED);
        assertThat(v1.getRejectionReason()).isEqualTo("Audio quality in Lesson 1 needs improvement.");
        verify(notificationWriter).write(eq(instructor), eq(NotificationType.COURSE_REJECTED), any(), any(), eq("COURSE"), eq(11L), any());
        verify(eventPublisher).publishEvent(any(AuthEmailEvent.class));
    }
}
