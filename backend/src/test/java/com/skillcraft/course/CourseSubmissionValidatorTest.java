package com.skillcraft.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.media.MediaCategory;
import com.skillcraft.media.MediaFile;
import com.skillcraft.media.StorageProviderType;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import java.math.BigDecimal;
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
class CourseSubmissionValidatorTest {

    @Mock
    private LessonRepository lessonRepository;
    @Mock
    private FinalBossConfigRepository finalBossConfigRepository;
    @Mock
    private AssessmentRepository assessmentRepository;
    @Mock
    private QuestionRepository questionRepository;
    @Mock
    private QuestionOptionRepository questionOptionRepository;

    private CourseSubmissionValidator validator;
    private Instant now;
    private User instructor;
    private Category category;
    private MediaFile coverImage;

    @BeforeEach
    void setUp() {
        validator = new CourseSubmissionValidator(
                lessonRepository,
                finalBossConfigRepository,
                assessmentRepository,
                questionRepository,
                questionOptionRepository
        );
        now = Instant.now();
        instructor = new User("inst@example.com", "hash", "Dr. Ada", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(instructor, "id", 10L);
        category = new Category("web-development", "Web Development", "Web dev", (short) 2, true);
        ReflectionTestUtils.setField(category, "id", 2);
        coverImage = new MediaFile(
                UUID.randomUUID(), StorageProviderType.LOCAL, "course_image/test.png",
                MediaCategory.COURSE_IMAGE, "cover.png", "image/png", "png", 1024L,
                "a".repeat(64), instructor, now
        );
        ReflectionTestUtils.setField(coverImage, "id", 99L);
    }

    @Test
    void rejectsWhenCoverImageMissing() {
        Course course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 1L);
        CourseVersion version = new CourseVersion(
                course, 1, "Java 21", "Desc", category, "Beginners", (byte) 1, null, 0, now
        );
        ReflectionTestUtils.setField(version, "id", 100L);

        assertThatThrownBy(() -> validator.validateForSubmissionOrApproval(version))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("COURSE_IMAGE_REQUIRED");
    }

    @Test
    void validatesCompleteCourseAndComputesTotalRequiredXp() {
        Course course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 1L);
        CourseVersion version = new CourseVersion(
                course, 1, "Java 21", "Desc", category, "Beginners", (byte) 2, coverImage, 0, now
        );
        ReflectionTestUtils.setField(version, "id", 100L);

        FixtureGraph graph = buildValidGraph(version, 1, 2, 2);
        stubGraph(version, graph);

        int xp = validator.validateForSubmissionOrApproval(version);
        assertThat(xp).isEqualTo(40);
    }

    @Test
    void rejectsQuestionWithMultipleCorrectOptionsPerP3C1() {
        Course course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 1L);
        CourseVersion version = new CourseVersion(
                course, 1, "Java 21", "Desc", category, "Beginners", (byte) 2, coverImage, 0, now
        );
        ReflectionTestUtils.setField(version, "id", 100L);

        FixtureGraph graph = buildValidGraph(version, 1, 2, 2);
        // Corrupt the first question to have two correct options
        Question firstQ = graph.questions.get(0);
        graph.options.removeIf(o -> o.getQuestion().getId().equals(firstQ.getId()));
        graph.options.add(option(9001L, firstQ, "A", true, (byte) 1));
        graph.options.add(option(9002L, firstQ, "B", true, (byte) 2));

        stubGraph(version, graph, false);

        assertThatThrownBy(() -> validator.validateForSubmissionOrApproval(version))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("SINGLE_CORRECT_OPTION_REQUIRED");
    }

    @Test
    void rejectsV2IfPublishedExerciseThresholdChanged() {
        Course course = new Course(instructor, now);
        ReflectionTestUtils.setField(course, "id", 1L);
        course.publishInitialVersion(100L, now);

        CourseVersion v2 = new CourseVersion(
                course, 2, "Java 21 v2", "Desc", category, "Beginners", (byte) 2, coverImage, 40, now
        );
        ReflectionTestUtils.setField(v2, "id", 200L);

        FixtureGraph v2Graph = buildValidGraph(v2, 1, 3, 2); // passingCount=2 in v2
        stubGraph(v2, v2Graph);

        // Published v1 had same lessonKey but passingCount=3
        Lesson pubLesson = Lesson.withExternalVideo(
                v2, v2Graph.lessons.get(0).getLessonKey(), "Lesson 1", null, 1,
                ExternalVideoProvider.YOUTUBE, "dQw4w9WgXcQ", "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ", now
        );
        ReflectionTestUtils.setField(pubLesson, "id", 501L);
        Assessment pubExercise = Assessment.lessonExercise(v2, pubLesson, 3, now);
        ReflectionTestUtils.setField(pubExercise, "id", 601L);

        when(lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(100L)).thenReturn(List.of(pubLesson));
        when(assessmentRepository.findByCourseVersionId(100L)).thenReturn(List.of(pubExercise));

        assertThatThrownBy(() -> validator.validateForSubmissionOrApproval(v2))
                .isInstanceOf(SkillCraftException.class)
                .extracting("errorCode")
                .isEqualTo("EXERCISE_THRESHOLD_IMMUTABLE");
    }

    private void stubGraph(CourseVersion version, FixtureGraph graph) {
        stubGraph(version, graph, true);
    }

    private void stubGraph(CourseVersion version, FixtureGraph graph, boolean stubBossConfig) {
        when(lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(version.getId())).thenReturn(graph.lessons);
        when(assessmentRepository.findByCourseVersionId(version.getId())).thenReturn(graph.assessments);
        List<Long> aIds = graph.assessments.stream().map(Assessment::getId).toList();
        when(questionRepository.findByAssessmentIdInOrderByAssessmentIdAscDisplayOrderAsc(aIds)).thenReturn(graph.questions);
        List<Long> qIds = graph.questions.stream().map(Question::getId).toList();
        when(questionOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(qIds)).thenReturn(graph.options);
        if (stubBossConfig) {
            when(finalBossConfigRepository.findById(version.getId())).thenReturn(Optional.of(graph.bossConfig));
        }
    }

    private FixtureGraph buildValidGraph(CourseVersion version, int lessonCount, int exQuestionCount, int exPassCount) {
        List<Lesson> lessons = new ArrayList<>();
        List<Assessment> assessments = new ArrayList<>();
        List<Question> questions = new ArrayList<>();
        List<QuestionOption> options = new ArrayList<>();

        long nextId = 1000L;
        for (int i = 1; i <= lessonCount; i++) {
            Lesson l = Lesson.withExternalVideo(
                    version, UUID.randomUUID(), "Lesson " + i, "Desc", i,
                    ExternalVideoProvider.YOUTUBE, "dQw4w9WgXcQ", "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ", now
            );
            ReflectionTestUtils.setField(l, "id", nextId++);
            lessons.add(l);

            Assessment check = Assessment.lessonCheck(version, l, now);
            ReflectionTestUtils.setField(check, "id", nextId++);
            assessments.add(check);
            for (int q = 1; q <= 5; q++) {
                Question question = new Question(check, QuestionType.TRUE_FALSE, "Check Q" + q, q, now);
                ReflectionTestUtils.setField(question, "id", nextId++);
                questions.add(question);
                options.add(option(nextId++, question, "True", true, (byte) 1));
                options.add(option(nextId++, question, "False", false, (byte) 2));
            }

            Assessment ex = Assessment.lessonExercise(version, l, exPassCount, now);
            ReflectionTestUtils.setField(ex, "id", nextId++);
            assessments.add(ex);
            for (int q = 1; q <= exQuestionCount; q++) {
                Question question = new Question(ex, QuestionType.MULTIPLE_CHOICE, "Ex Q" + q, q, now);
                ReflectionTestUtils.setField(question, "id", nextId++);
                questions.add(question);
                options.add(option(nextId++, question, "Right", true, (byte) 1));
                options.add(option(nextId++, question, "Wrong 1", false, (byte) 2));
                options.add(option(nextId++, question, "Wrong 2", false, (byte) 3));
            }
        }

        FinalBossConfig config = new FinalBossConfig(version, 2, new BigDecimal("70.00"), now);
        ReflectionTestUtils.setField(config, "courseVersionId", version.getId());

        for (byte slot = 1; slot <= 3; slot++) {
            Assessment model = Assessment.finalBossModel(version, slot, now);
            ReflectionTestUtils.setField(model, "id", nextId++);
            assessments.add(model);
            for (int q = 1; q <= 2; q++) {
                Question question = new Question(model, QuestionType.TRUE_FALSE, "Boss M" + slot + " Q" + q, q, now);
                ReflectionTestUtils.setField(question, "id", nextId++);
                questions.add(question);
                options.add(option(nextId++, question, "True", true, (byte) 1));
                options.add(option(nextId++, question, "False", false, (byte) 2));
            }
        }

        return new FixtureGraph(lessons, assessments, questions, options, config);
    }

    private static QuestionOption option(Long id, Question q, String text, boolean correct, byte order) {
        QuestionOption opt = new QuestionOption(q, text, correct, order);
        ReflectionTestUtils.setField(opt, "id", id);
        return opt;
    }

    private record FixtureGraph(
            List<Lesson> lessons,
            List<Assessment> assessments,
            List<Question> questions,
            List<QuestionOption> options,
            FinalBossConfig bossConfig
    ) {
    }
}
