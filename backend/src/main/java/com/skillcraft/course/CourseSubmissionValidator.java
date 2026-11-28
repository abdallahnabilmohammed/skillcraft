package com.skillcraft.course;

import com.skillcraft.exception.DomainExceptions;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Validates that a CourseVersion meets every SRS requirement (FR-COURSE-04, FR-LEARN-07,
 * P3-C1, D2) prior to submission or approval.
 */
@Component
public class CourseSubmissionValidator {

    public static final int REQUIRED_LESSON_XP_PER_LESSON = 40;
    public static final int LESSON_CHECK_QUESTION_COUNT = 5;
    public static final int LESSON_CHECK_PASSING_COUNT = 4;

    private final LessonRepository lessonRepository;
    private final FinalBossConfigRepository finalBossConfigRepository;
    private final AssessmentRepository assessmentRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;

    public CourseSubmissionValidator(
            LessonRepository lessonRepository,
            FinalBossConfigRepository finalBossConfigRepository,
            AssessmentRepository assessmentRepository,
            QuestionRepository questionRepository,
            QuestionOptionRepository questionOptionRepository
    ) {
        this.lessonRepository = lessonRepository;
        this.finalBossConfigRepository = finalBossConfigRepository;
        this.assessmentRepository = assessmentRepository;
        this.questionRepository = questionRepository;
        this.questionOptionRepository = questionOptionRepository;
    }

    /**
     * Validates a candidate CourseVersion and returns its computed totalRequiredLessonXp.
     */
    public int validateForSubmissionOrApproval(CourseVersion version) {
        if (version.getCourseImageMedia() == null) {
            throw DomainExceptions.badRequest(
                    "COURSE_IMAGE_REQUIRED",
                    "A course cover image is required before submission."
            );
        }

        List<Lesson> lessons = lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(version.getId());
        if (lessons.isEmpty()) {
            throw DomainExceptions.badRequest(
                    "LESSONS_REQUIRED",
                    "A course must contain at least one lesson before submission."
            );
        }

        List<Assessment> assessments = assessmentRepository.findByCourseVersionId(version.getId());
        List<Long> assessmentIds = assessments.stream().map(Assessment::getId).toList();
        Map<Long, List<Question>> questionsByAssessment = new HashMap<>();
        Map<Long, List<QuestionOption>> optionsByQuestion = new HashMap<>();

        if (!assessmentIds.isEmpty()) {
            List<Question> allQuestions = questionRepository
                    .findByAssessmentIdInOrderByAssessmentIdAscDisplayOrderAsc(assessmentIds);
            for (Question q : allQuestions) {
                questionsByAssessment.computeIfAbsent(q.getAssessment().getId(), k -> new java.util.ArrayList<>()).add(q);
            }

            List<Long> questionIds = allQuestions.stream().map(Question::getId).toList();
            if (!questionIds.isEmpty()) {
                List<QuestionOption> allOptions = questionOptionRepository
                        .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(questionIds);
                for (QuestionOption opt : allOptions) {
                    optionsByQuestion.computeIfAbsent(opt.getQuestion().getId(), k -> new java.util.ArrayList<>()).add(opt);
                }
            }
        }

        Map<Long, Assessment> checksByLessonId = new HashMap<>();
        Map<Long, Assessment> exercisesByLessonId = new HashMap<>();
        Map<Byte, Assessment> bossModelsBySlot = new HashMap<>();

        for (Assessment a : assessments) {
            switch (a.getAssessmentType()) {
                case LESSON_CHECK -> checksByLessonId.put(a.getLesson().getId(), a);
                case LESSON_EXERCISE -> exercisesByLessonId.put(a.getLesson().getId(), a);
                case FINAL_BOSS_MODEL -> bossModelsBySlot.put(a.getModelSlot(), a);
            }
        }

        // Validate every lesson has valid video, 5-question check, and valid exercise
        for (Lesson lesson : lessons) {
            validateLessonVideo(lesson);

            Assessment check = checksByLessonId.get(lesson.getId());
            if (check == null) {
                throw DomainExceptions.badRequest(
                        "LESSON_CHECK_REQUIRED",
                        "Lesson '" + lesson.getTitle() + "' must have a 5-question Lesson Check."
                );
            }
            if (check.getPassingCorrectCount() == null || check.getPassingCorrectCount() != LESSON_CHECK_PASSING_COUNT) {
                throw DomainExceptions.badRequest(
                        "INVALID_LESSON_CHECK_THRESHOLD",
                        "Lesson Check passing threshold must be 4 out of 5."
                );
            }
            List<Question> checkQuestions = questionsByAssessment.getOrDefault(check.getId(), List.of());
            if (checkQuestions.size() != LESSON_CHECK_QUESTION_COUNT) {
                throw DomainExceptions.badRequest(
                        "INVALID_LESSON_CHECK_QUESTIONS",
                        "Lesson '" + lesson.getTitle() + "' Lesson Check must contain exactly 5 questions."
                );
            }
            validateQuestions(checkQuestions, optionsByQuestion, "Lesson Check for '" + lesson.getTitle() + "'");

            Assessment exercise = exercisesByLessonId.get(lesson.getId());
            if (exercise == null) {
                throw DomainExceptions.badRequest(
                        "LESSON_EXERCISE_REQUIRED",
                        "Lesson '" + lesson.getTitle() + "' must have a Lesson Exercise."
                );
            }
            List<Question> exerciseQuestions = questionsByAssessment.getOrDefault(exercise.getId(), List.of());
            if (exerciseQuestions.isEmpty()) {
                throw DomainExceptions.badRequest(
                        "INVALID_LESSON_EXERCISE_QUESTIONS",
                        "Lesson '" + lesson.getTitle() + "' Exercise must contain at least 1 question."
                );
            }
            Integer passCount = exercise.getPassingCorrectCount();
            if (passCount == null || passCount < 1 || passCount > exerciseQuestions.size()) {
                throw DomainExceptions.badRequest(
                        "INVALID_EXERCISE_THRESHOLD",
                        "Lesson '" + lesson.getTitle() + "' Exercise passing threshold must be between 1 and its question count."
                );
            }
            validateQuestions(exerciseQuestions, optionsByQuestion, "Exercise for '" + lesson.getTitle() + "'");
        }

        // Validate Final Boss Config & all 3 models with equal question count
        Optional<FinalBossConfig> bossConfigOpt = finalBossConfigRepository.findById(version.getId());
        if (bossConfigOpt.isEmpty()) {
            throw DomainExceptions.badRequest(
                    "FINAL_BOSS_CONFIG_REQUIRED",
                    "Final Boss exam configuration is required before submission."
            );
        }
        FinalBossConfig bossConfig = bossConfigOpt.get();
        if (bossConfig.getQuestionsPerModel() < 1
                || bossConfig.getPassingPercentage() == null
                || bossConfig.getPassingPercentage().compareTo(BigDecimal.ZERO) <= 0
                || bossConfig.getPassingPercentage().compareTo(new BigDecimal("100.00")) > 0) {
            throw DomainExceptions.badRequest(
                    "INVALID_FINAL_BOSS_CONFIG",
                    "Final Boss configuration must specify >= 1 question per model and a passing percentage in (0, 100]."
            );
        }

        for (byte slot = 1; slot <= 3; slot++) {
            Assessment model = bossModelsBySlot.get(slot);
            if (model == null) {
                throw DomainExceptions.badRequest(
                        "FINAL_BOSS_MODELS_INCOMPLETE",
                        "Final Boss exam must define all 3 distinct models (missing model " + slot + ")."
                );
            }
            List<Question> modelQuestions = questionsByAssessment.getOrDefault(model.getId(), List.of());
            if (modelQuestions.size() != bossConfig.getQuestionsPerModel()) {
                throw DomainExceptions.badRequest(
                        "FINAL_BOSS_MODEL_QUESTION_COUNT_MISMATCH",
                        "Final Boss model " + slot + " must contain exactly "
                                + bossConfig.getQuestionsPerModel() + " questions."
                );
            }
            validateQuestions(modelQuestions, optionsByQuestion, "Final Boss model " + slot);
        }

        // D2 & FR-LEARN-07 checks for v2+ update versions against current published version
        Long publishedVersionId = version.getCourse().getCurrentPublishedVersionId();
        if (publishedVersionId != null && !publishedVersionId.equals(version.getId())) {
            validateVersionContinuity(publishedVersionId, lessons, exercisesByLessonId);
        }

        return lessons.size() * REQUIRED_LESSON_XP_PER_LESSON;
    }

    private void validateVersionContinuity(
            Long publishedVersionId,
            List<Lesson> candidateLessons,
            Map<Long, Assessment> candidateExercisesByLessonId
    ) {
        List<Lesson> publishedLessons = lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(publishedVersionId);
        Set<UUID> candidateKeys = candidateLessons.stream().map(Lesson::getLessonKey).collect(Collectors.toSet());

        Map<UUID, Assessment> candidateExercisesByKey = new HashMap<>();
        for (Lesson lesson : candidateLessons) {
            Assessment ex = candidateExercisesByLessonId.get(lesson.getId());
            if (ex != null) {
                candidateExercisesByKey.put(lesson.getLessonKey(), ex);
            }
        }

        Map<UUID, Assessment> publishedExercisesByKey = assessmentRepository
                .findByCourseVersionId(publishedVersionId)
                .stream()
                .filter(a -> a.getAssessmentType() == AssessmentType.LESSON_EXERCISE)
                .collect(Collectors.toMap(Assessment::getLessonKey, a -> a));

        for (Lesson pubLesson : publishedLessons) {
            if (!candidateKeys.contains(pubLesson.getLessonKey())) {
                throw DomainExceptions.conflict(
                        "PUBLISHED_LESSON_MISSING",
                        "Previously published lesson '" + pubLesson.getTitle() + "' cannot be removed in a new version."
                );
            }
            Assessment pubEx = publishedExercisesByKey.get(pubLesson.getLessonKey());
            Assessment candEx = candidateExercisesByKey.get(pubLesson.getLessonKey());
            if (pubEx != null && candEx != null
                    && !pubEx.getPassingCorrectCount().equals(candEx.getPassingCorrectCount())) {
                throw DomainExceptions.conflict(
                        "EXERCISE_THRESHOLD_IMMUTABLE",
                        "Passing threshold for previously published lesson '" + pubLesson.getTitle()
                                + "' exercise cannot be changed after publication."
                );
            }
        }
    }

    private static void validateLessonVideo(Lesson lesson) {
        if (lesson.getVideoSourceType() == VideoSourceType.UPLOADED_FILE) {
            if (lesson.getVideoMedia() == null) {
                throw DomainExceptions.badRequest(
                        "LESSON_VIDEO_REQUIRED",
                        "Lesson '" + lesson.getTitle() + "' must have an uploaded video file."
                );
            }
        } else if (lesson.getVideoSourceType() == VideoSourceType.EXTERNAL_URL) {
            if (lesson.getExternalVideoProvider() == null
                    || lesson.getExternalVideoId() == null
                    || lesson.getExternalVideoEmbedUrl() == null) {
                throw DomainExceptions.badRequest(
                        "LESSON_VIDEO_REQUIRED",
                        "Lesson '" + lesson.getTitle() + "' must have a valid YouTube or Vimeo link."
                );
            }
        }
    }

    private static void validateQuestions(
            List<Question> questions,
            Map<Long, List<QuestionOption>> optionsByQuestion,
            String contextLabel
    ) {
        for (Question q : questions) {
            List<QuestionOption> options = optionsByQuestion.getOrDefault(q.getId(), List.of());
            if (q.getQuestionType() == QuestionType.TRUE_FALSE && options.size() != 2) {
                throw DomainExceptions.badRequest(
                        "INVALID_TRUE_FALSE_OPTIONS",
                        contextLabel + " question #" + q.getDisplayOrder() + " (TRUE_FALSE) must have exactly 2 options."
                );
            }
            if (q.getQuestionType() == QuestionType.MULTIPLE_CHOICE && options.size() < 2) {
                throw DomainExceptions.badRequest(
                        "INVALID_MCQ_OPTIONS",
                        contextLabel + " question #" + q.getDisplayOrder() + " must have at least 2 options."
                );
            }
            long correctCount = options.stream().filter(QuestionOption::isCorrect).count();
            if (correctCount != 1) {
                throw DomainExceptions.badRequest(
                        "SINGLE_CORRECT_OPTION_REQUIRED",
                        contextLabel + " question #" + q.getDisplayOrder() + " must have exactly 1 correct option."
                );
            }
        }
    }
}
