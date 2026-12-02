package com.skillcraft.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.admin.AdminUserService;
import com.skillcraft.admin.InstructorDeactivationCascadeService;
import com.skillcraft.auth.SessionService;
import com.skillcraft.common.LikePatternUtil;
import com.skillcraft.course.dto.CourseVersionDetailResponse;
import com.skillcraft.course.dto.PublicCourseDetailResponse;
import com.skillcraft.media.MediaCategory;
import com.skillcraft.media.MediaFile;
import com.skillcraft.media.MediaFileRepository;
import com.skillcraft.media.MediaService;
import com.skillcraft.media.StorageProviderType;
import com.skillcraft.notification.NotificationWriter;
import com.skillcraft.user.AccountStatus;
import com.skillcraft.user.InstructorApplicationRepository;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import com.skillcraft.user.UserRole;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class Priority4BusinessLogicAndQueriesTest {

    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private CourseRepository courseRepository;
    @Mock
    private CourseVersionRepository courseVersionRepository;
    @Mock
    private LessonRepository lessonRepository;
    @Mock
    private LearningMaterialRepository learningMaterialRepository;
    @Mock
    private FavoriteCourseRepository favoriteCourseRepository;
    @Mock
    private InstructorProfileRepository instructorProfileRepository;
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
    private CourseLifecycleCascadeService cascadeService;
    @Mock
    private InstructorApplicationRepository instructorApplicationRepository;
    @Mock
    private SessionService sessionService;
    @Mock
    private InstructorDeactivationCascadeService deactivationCascadeService;
    @Mock
    private NotificationWriter notificationWriter;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private JdbcTemplate jdbcTemplate;

    @Test
    void likePatternUtilEscapesWildcardsAndLowercasesPerM511() {
        assertThat(LikePatternUtil.toLowerContainsPattern(null)).isNull();
        assertThat(LikePatternUtil.toLowerContainsPattern("   ")).isNull();
        assertThat(LikePatternUtil.toLowerContainsPattern(" Java 21 ")).isEqualTo("%java 21%");
        assertThat(LikePatternUtil.toLowerContainsPattern("100%_Test[A]\\b"))
                .isEqualTo("%100\\%\\_test\\[a]\\\\b%");
    }

    @Test
    void searchPublishedCoursesPassesEscapedLikePatternPerM511() {
        CourseDiscoveryService discoveryService = new CourseDiscoveryService(
                categoryRepository,
                courseVersionRepository,
                lessonRepository,
                learningMaterialRepository,
                favoriteCourseRepository,
                instructorProfileRepository
        );
        PageRequest pageable = PageRequest.of(0, 10);
        when(courseVersionRepository.searchPublishedCourses(
                eq(CoursePublicationStatus.PUBLISHED),
                eq(CourseVersionApprovalStatus.APPROVED_PUBLISHED),
                eq(AccountStatus.ACTIVE),
                eq(null),
                eq(null),
                eq(null),
                eq("%100\\%\\_java%"),
                eq(pageable)
        )).thenReturn(Page.empty(pageable));

        discoveryService.searchPublishedCourses("100%_Java", null, null, null, pageable, null);

        verify(courseVersionRepository).searchPublishedCourses(
                eq(CoursePublicationStatus.PUBLISHED),
                eq(CourseVersionApprovalStatus.APPROVED_PUBLISHED),
                eq(AccountStatus.ACTIVE),
                eq(null),
                eq(null),
                eq(null),
                eq("%100\\%\\_java%"),
                eq(pageable)
        );
    }

    @Test
    void adminListUsersPassesEscapedLikePatternPerM511() {
        AdminUserService adminUserService = new AdminUserService(
                userRepository,
                instructorProfileRepository,
                instructorApplicationRepository,
                sessionService,
                deactivationCascadeService,
                notificationWriter,
                eventPublisher,
                jdbcTemplate
        );
        PageRequest pageable = PageRequest.of(0, 20);
        when(userRepository.searchUsers(eq("%ada\\_100\\%%"), eq(null), eq(null), eq(pageable)))
                .thenReturn(Page.empty(pageable));

        adminUserService.listUsers("Ada_100%", null, null, pageable);

        verify(userRepository).searchUsers(eq("%ada\\_100\\%%"), eq(null), eq(null), eq(pageable));
    }

    @Test
    void getPublishedCourseDetailUsesCountQueryInsteadOfLoadingMaterialsPerM510() {
        CourseDiscoveryService discoveryService = new CourseDiscoveryService(
                categoryRepository,
                courseVersionRepository,
                lessonRepository,
                learningMaterialRepository,
                favoriteCourseRepository,
                instructorProfileRepository
        );
        Instant now = Instant.now();
        User instructor = new User("inst@example.com", "hash", "Prof Ada", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(instructor, "id", 10L);
        Category category = new Category("java", "Java", "Java", (short) 1, true);
        ReflectionTestUtils.setField(category, "id", 1);
        Course course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 100L);
        course.publishInitialVersion(200L, now);
        CourseVersion version = new CourseVersion(
                course, 1, "Java", "Desc", category, "Devs", (byte) 2, null, 40, now
        );
        ReflectionTestUtils.setField(version, "id", 200L);

        when(courseVersionRepository.findPublishedDetailByCourseId(100L)).thenReturn(Optional.of(version));
        when(lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(200L)).thenReturn(List.of());
        when(learningMaterialRepository.countByCourseVersionId(200L)).thenReturn(7L);
        when(instructorProfileRepository.findById(10L)).thenReturn(Optional.empty());

        PublicCourseDetailResponse detail = discoveryService.getPublishedCourseDetail(100L, null);

        assertThat(detail.materialCount()).isEqualTo(7);
        verify(learningMaterialRepository).countByCourseVersionId(200L);
        verify(learningMaterialRepository, never()).findByCourseVersionIdOrderByDisplayOrderAsc(any());
    }

    @Test
    void listCourseVersionsBatchLoadsSnapshotsWithoutNPlusOnePerM510() {
        CourseVersionSnapshotService snapshotService = new CourseVersionSnapshotService(
                courseVersionRepository,
                lessonRepository,
                learningMaterialRepository,
                finalBossConfigRepository,
                assessmentRepository,
                questionRepository,
                questionOptionRepository
        );
        InstructorCourseService instructorCourseService = new InstructorCourseService(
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

        Instant now = Instant.now();
        User instructor = new User("inst@example.com", "hash", "Prof Ada", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(instructor, "id", 10L);
        Category category = new Category("java", "Java", "Java", (short) 1, true);
        ReflectionTestUtils.setField(category, "id", 1);
        Course course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 100L);

        CourseVersion v2 = new CourseVersion(course, 2, "Java v2", "Desc 2", category, "Devs", (byte) 2, null, 80, now);
        ReflectionTestUtils.setField(v2, "id", 202L);
        CourseVersion v1 = new CourseVersion(course, 1, "Java v1", "Desc 1", category, "Devs", (byte) 2, null, 40, now);
        ReflectionTestUtils.setField(v1, "id", 201L);

        MediaFile pdf = new MediaFile(
                UUID.randomUUID(), StorageProviderType.LOCAL, "materials/guide.pdf",
                MediaCategory.LEARNING_MATERIAL, "guide.pdf", "application/pdf", "pdf", 1024L,
                "a".repeat(64), instructor, now
        );
        ReflectionTestUtils.setField(pdf, "id", 55L);
        LearningMaterial m1 = new LearningMaterial(v1, "Guide", "PDF", pdf, 1, now);
        ReflectionTestUtils.setField(m1, "id", 601L);

        FinalBossConfig cfg2 = new FinalBossConfig(v2, 5, new BigDecimal("70.00"), now);
        ReflectionTestUtils.setField(cfg2, "courseVersionId", 202L);

        when(courseRepository.findWithInstructorById(100L)).thenReturn(Optional.of(course));
        when(courseVersionRepository.findDetailedByCourseIdOrderByVersionNumberDesc(100L))
                .thenReturn(List.of(v2, v1));
        when(lessonRepository.findByCourseVersionIdInOrderByCourseVersionIdAscDisplayOrderAsc(List.of(202L, 201L)))
                .thenReturn(List.of());
        when(learningMaterialRepository.findByCourseVersionIdInOrderByCourseVersionIdAscDisplayOrderAsc(List.of(202L, 201L)))
                .thenReturn(List.of(m1));
        when(finalBossConfigRepository.findAllById(List.of(202L, 201L))).thenReturn(List.of(cfg2));
        when(assessmentRepository.findByCourseVersionIdIn(List.of(202L, 201L))).thenReturn(List.of());

        List<CourseVersionDetailResponse> results = instructorCourseService.listCourseVersions(10L, 100L);

        assertThat(results).hasSize(2);
        assertThat(results.get(0).versionNumber()).isEqualTo(2);
        assertThat(results.get(0).finalBossConfig()).isNotNull();
        assertThat(results.get(0).materials()).isEmpty();
        assertThat(results.get(1).versionNumber()).isEqualTo(1);
        assertThat(results.get(1).materials()).hasSize(1);

        // Verify zero N+1 per-version queries
        verify(courseVersionRepository, never()).findDetailedById(any());
        verify(lessonRepository, never()).findByCourseVersionIdOrderByDisplayOrderAsc(any());
        verify(learningMaterialRepository, never()).findByCourseVersionIdOrderByDisplayOrderAsc(any());
        verify(finalBossConfigRepository, never()).findById(any());
        verify(assessmentRepository, never()).findByCourseVersionId(any());
    }
}
