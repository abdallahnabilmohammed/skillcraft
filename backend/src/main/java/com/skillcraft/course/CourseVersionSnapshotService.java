package com.skillcraft.course;

import com.skillcraft.course.dto.AssessmentDetailResponse;
import com.skillcraft.course.dto.CategoryResponse;
import com.skillcraft.course.dto.CourseVersionDetailResponse;
import com.skillcraft.course.dto.FinalBossConfigResponse;
import com.skillcraft.course.dto.LearningMaterialResponse;
import com.skillcraft.course.dto.LessonDetailResponse;
import com.skillcraft.course.dto.QuestionOptionResponse;
import com.skillcraft.course.dto.QuestionResponse;
import com.skillcraft.media.MediaFile;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Batch-loads full CourseVersion detail trees without N+1 queries and deep-clones
 * published snapshots into new editable v2+ drafts preserving stable lesson_keys (D2).
 */
@Service
public class CourseVersionSnapshotService {

    private final CourseVersionRepository courseVersionRepository;
    private final LessonRepository lessonRepository;
    private final LearningMaterialRepository learningMaterialRepository;
    private final FinalBossConfigRepository finalBossConfigRepository;
    private final AssessmentRepository assessmentRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;

    public CourseVersionSnapshotService(
            CourseVersionRepository courseVersionRepository,
            LessonRepository lessonRepository,
            LearningMaterialRepository learningMaterialRepository,
            FinalBossConfigRepository finalBossConfigRepository,
            AssessmentRepository assessmentRepository,
            QuestionRepository questionRepository,
            QuestionOptionRepository questionOptionRepository
    ) {
        this.courseVersionRepository = courseVersionRepository;
        this.lessonRepository = lessonRepository;
        this.learningMaterialRepository = learningMaterialRepository;
        this.finalBossConfigRepository = finalBossConfigRepository;
        this.assessmentRepository = assessmentRepository;
        this.questionRepository = questionRepository;
        this.questionOptionRepository = questionOptionRepository;
    }

    @Transactional(readOnly = true)
    public CourseVersionDetailResponse toDetailResponse(CourseVersion version) {
        List<Lesson> lessons = lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(version.getId());
        List<LearningMaterial> materials = learningMaterialRepository.findByCourseVersionIdOrderByDisplayOrderAsc(version.getId());
        Optional<FinalBossConfig> bossConfigOpt = finalBossConfigRepository.findById(version.getId());
        List<Assessment> assessments = assessmentRepository.findByCourseVersionId(version.getId());

        Map<Long, List<Question>> questionsByAssessment = new HashMap<>();
        Map<Long, List<QuestionOption>> optionsByQuestion = new HashMap<>();
        loadQuestionsAndOptions(assessments, questionsByAssessment, optionsByQuestion);

        return assembleDetailResponse(
                version, lessons, materials, bossConfigOpt.orElse(null), assessments, questionsByAssessment, optionsByQuestion
        );
    }

    @Transactional(readOnly = true)
    public List<CourseVersionDetailResponse> toDetailResponses(List<CourseVersion> versions) {
        if (versions == null || versions.isEmpty()) {
            return List.of();
        }
        if (versions.size() == 1) {
            return List.of(toDetailResponse(versions.getFirst()));
        }

        List<Long> versionIds = versions.stream().map(CourseVersion::getId).toList();

        Map<Long, List<Lesson>> lessonsByVersion = new HashMap<>();
        for (Lesson lesson : lessonRepository.findByCourseVersionIdInOrderByCourseVersionIdAscDisplayOrderAsc(versionIds)) {
            lessonsByVersion.computeIfAbsent(lesson.getCourseVersion().getId(), k -> new ArrayList<>()).add(lesson);
        }

        Map<Long, List<LearningMaterial>> materialsByVersion = new HashMap<>();
        for (LearningMaterial material : learningMaterialRepository
                .findByCourseVersionIdInOrderByCourseVersionIdAscDisplayOrderAsc(versionIds)) {
            materialsByVersion.computeIfAbsent(material.getCourseVersion().getId(), k -> new ArrayList<>()).add(material);
        }

        Map<Long, FinalBossConfig> bossConfigByVersion = new HashMap<>();
        for (FinalBossConfig cfg : finalBossConfigRepository.findAllById(versionIds)) {
            Long vid = cfg.getCourseVersionId() != null ? cfg.getCourseVersionId() : cfg.getCourseVersion().getId();
            bossConfigByVersion.put(vid, cfg);
        }

        List<Assessment> allAssessments = assessmentRepository.findByCourseVersionIdIn(versionIds);
        Map<Long, List<Assessment>> assessmentsByVersion = new HashMap<>();
        for (Assessment a : allAssessments) {
            assessmentsByVersion.computeIfAbsent(a.getCourseVersion().getId(), k -> new ArrayList<>()).add(a);
        }

        Map<Long, List<Question>> questionsByAssessment = new HashMap<>();
        Map<Long, List<QuestionOption>> optionsByQuestion = new HashMap<>();
        loadQuestionsAndOptions(allAssessments, questionsByAssessment, optionsByQuestion);

        List<CourseVersionDetailResponse> results = new ArrayList<>(versions.size());
        for (CourseVersion v : versions) {
            results.add(assembleDetailResponse(
                    v,
                    lessonsByVersion.getOrDefault(v.getId(), List.of()),
                    materialsByVersion.getOrDefault(v.getId(), List.of()),
                    bossConfigByVersion.get(v.getId()),
                    assessmentsByVersion.getOrDefault(v.getId(), List.of()),
                    questionsByAssessment,
                    optionsByQuestion
            ));
        }
        return results;
    }

    private void loadQuestionsAndOptions(
            List<Assessment> assessments,
            Map<Long, List<Question>> questionsByAssessment,
            Map<Long, List<QuestionOption>> optionsByQuestion
    ) {
        List<Long> assessmentIds = assessments.stream().map(Assessment::getId).toList();
        if (assessmentIds.isEmpty()) {
            return;
        }
        List<Question> questions = questionRepository
                .findByAssessmentIdInOrderByAssessmentIdAscDisplayOrderAsc(assessmentIds);
        for (Question q : questions) {
            questionsByAssessment.computeIfAbsent(q.getAssessment().getId(), k -> new ArrayList<>()).add(q);
        }

        List<Long> questionIds = questions.stream().map(Question::getId).toList();
        if (!questionIds.isEmpty()) {
            List<QuestionOption> options = questionOptionRepository
                    .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(questionIds);
            for (QuestionOption opt : options) {
                optionsByQuestion.computeIfAbsent(opt.getQuestion().getId(), k -> new ArrayList<>()).add(opt);
            }
        }
    }

    private CourseVersionDetailResponse assembleDetailResponse(
            CourseVersion version,
            List<Lesson> lessons,
            List<LearningMaterial> materials,
            FinalBossConfig bossConfig,
            List<Assessment> assessments,
            Map<Long, List<Question>> questionsByAssessment,
            Map<Long, List<QuestionOption>> optionsByQuestion
    ) {
        Map<Long, AssessmentDetailResponse> checksByLessonId = new HashMap<>();
        Map<Long, AssessmentDetailResponse> exercisesByLessonId = new HashMap<>();
        List<AssessmentDetailResponse> bossModels = new ArrayList<>();

        for (Assessment a : assessments) {
            AssessmentDetailResponse dto = toAssessmentDto(a, questionsByAssessment, optionsByQuestion);
            switch (a.getAssessmentType()) {
                case LESSON_CHECK -> checksByLessonId.put(a.getLesson().getId(), dto);
                case LESSON_EXERCISE -> exercisesByLessonId.put(a.getLesson().getId(), dto);
                case FINAL_BOSS_MODEL -> bossModels.add(dto);
            }
        }
        bossModels.sort(Comparator.comparingInt(m -> m.modelSlot() != null ? m.modelSlot() : 0));

        List<LessonDetailResponse> lessonDtos = lessons.stream()
                .map(l -> new LessonDetailResponse(
                        l.getId(),
                        l.getLessonKey(),
                        l.getTitle(),
                        l.getDescription(),
                        l.getDisplayOrder(),
                        l.getVideoSourceType(),
                        l.getVideoMedia() != null ? l.getVideoMedia().getPublicId() : null,
                        l.getVideoMedia() != null ? "/api/v1/media/files/" + l.getVideoMedia().getPublicId() : null,
                        l.getExternalVideoProvider(),
                        l.getExternalVideoId(),
                        l.getExternalVideoEmbedUrl(),
                        checksByLessonId.get(l.getId()),
                        exercisesByLessonId.get(l.getId())
                ))
                .toList();

        List<LearningMaterialResponse> materialDtos = materials.stream()
                .map(m -> {
                    MediaFile mf = m.getMediaFile();
                    return new LearningMaterialResponse(
                            m.getId(),
                            m.getTitle(),
                            m.getDescription(),
                            m.getDisplayOrder(),
                            mf.getPublicId(),
                            mf.getOriginalFilename(),
                            mf.getMimeType(),
                            mf.getSizeBytes(),
                            "/api/v1/media/files/" + mf.getPublicId()
                    );
                })
                .toList();

        FinalBossConfigResponse bossConfigDto = bossConfig != null
                ? new FinalBossConfigResponse(
                        bossConfig.getQuestionsPerModel(),
                        bossConfig.getPassingPercentage(),
                        bossConfig.getUpdatedAt()
                )
                : null;

        Course course = version.getCourse();
        MediaFile image = version.getCourseImageMedia();

        return new CourseVersionDetailResponse(
                course.getId(),
                version.getId(),
                version.getVersionNumber(),
                course.getPublicationStatus(),
                version.getApprovalStatus(),
                course.isHasEverBeenPublished(),
                version.getName(),
                version.getDescription(),
                CategoryResponse.from(version.getCategory()),
                version.getTargetAudience(),
                Byte.toUnsignedInt(version.getDifficultyLevel()),
                image != null ? image.getPublicId() : null,
                image != null ? "/api/v1/media/files/" + image.getPublicId() : null,
                version.getTotalRequiredLessonXp(),
                course.getInstructor().getId(),
                course.getInstructor().getDisplayName(),
                version.getSubmittedAt(),
                version.getReviewedAt(),
                version.getRejectionReason(),
                version.getCreatedAt(),
                version.getUpdatedAt(),
                lessonDtos,
                materialDtos,
                bossConfigDto,
                bossModels
        );
    }

    @Transactional
    public CourseVersion cloneToNewDraftVersion(CourseVersion source, int nextVersionNumber, Instant now) {
        CourseVersion draft = new CourseVersion(
                source.getCourse(),
                nextVersionNumber,
                source.getName(),
                source.getDescription(),
                source.getCategory(),
                source.getTargetAudience(),
                source.getDifficultyLevel(),
                source.getCourseImageMedia(),
                source.getTotalRequiredLessonXp(),
                now
        );
        draft = courseVersionRepository.save(draft);

        // Clone lessons preserving exact lesson_key UUIDs
        List<Lesson> sourceLessons = lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(source.getId());
        Map<Long, Lesson> clonedLessonBySourceId = new HashMap<>();
        for (Lesson srcLesson : sourceLessons) {
            Lesson cloned = srcLesson.getVideoSourceType() == VideoSourceType.UPLOADED_FILE
                    ? Lesson.withUploadedVideo(
                            draft,
                            srcLesson.getLessonKey(),
                            srcLesson.getTitle(),
                            srcLesson.getDescription(),
                            srcLesson.getDisplayOrder(),
                            srcLesson.getVideoMedia(),
                            now
                    )
                    : Lesson.withExternalVideo(
                            draft,
                            srcLesson.getLessonKey(),
                            srcLesson.getTitle(),
                            srcLesson.getDescription(),
                            srcLesson.getDisplayOrder(),
                            srcLesson.getExternalVideoProvider(),
                            srcLesson.getExternalVideoId(),
                            srcLesson.getExternalVideoEmbedUrl(),
                            now
                    );
            cloned = lessonRepository.save(cloned);
            clonedLessonBySourceId.put(srcLesson.getId(), cloned);
        }

        // Clone optional learning materials
        List<LearningMaterial> sourceMaterials = learningMaterialRepository
                .findByCourseVersionIdOrderByDisplayOrderAsc(source.getId());
        for (LearningMaterial srcMat : sourceMaterials) {
            learningMaterialRepository.save(new LearningMaterial(
                    draft,
                    srcMat.getTitle(),
                    srcMat.getDescription(),
                    srcMat.getMediaFile(),
                    srcMat.getDisplayOrder(),
                    now
            ));
        }

        // Clone Final Boss config
        Optional<FinalBossConfig> srcBossConfig = finalBossConfigRepository.findById(source.getId());
        if (srcBossConfig.isPresent()) {
            FinalBossConfig cfg = srcBossConfig.get();
            finalBossConfigRepository.save(new FinalBossConfig(
                    draft,
                    cfg.getQuestionsPerModel(),
                    cfg.getPassingPercentage(),
                    now
            ));
        }

        // Clone assessments, questions, and options
        List<Assessment> sourceAssessments = assessmentRepository.findByCourseVersionId(source.getId());
        List<Long> sourceAssessmentIds = sourceAssessments.stream().map(Assessment::getId).toList();
        Map<Long, List<Question>> questionsByAssessment = new HashMap<>();
        Map<Long, List<QuestionOption>> optionsByQuestion = new HashMap<>();

        if (!sourceAssessmentIds.isEmpty()) {
            List<Question> srcQuestions = questionRepository
                    .findByAssessmentIdInOrderByAssessmentIdAscDisplayOrderAsc(sourceAssessmentIds);
            for (Question q : srcQuestions) {
                questionsByAssessment.computeIfAbsent(q.getAssessment().getId(), k -> new ArrayList<>()).add(q);
            }
            List<Long> srcQuestionIds = srcQuestions.stream().map(Question::getId).toList();
            if (!srcQuestionIds.isEmpty()) {
                List<QuestionOption> srcOptions = questionOptionRepository
                        .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(srcQuestionIds);
                for (QuestionOption opt : srcOptions) {
                    optionsByQuestion.computeIfAbsent(opt.getQuestion().getId(), k -> new ArrayList<>()).add(opt);
                }
            }
        }

        for (Assessment srcAssessment : sourceAssessments) {
            Assessment clonedAssessment = switch (srcAssessment.getAssessmentType()) {
                case LESSON_CHECK -> Assessment.lessonCheck(
                        draft,
                        clonedLessonBySourceId.get(srcAssessment.getLesson().getId()),
                        now
                );
                case LESSON_EXERCISE -> Assessment.lessonExercise(
                        draft,
                        clonedLessonBySourceId.get(srcAssessment.getLesson().getId()),
                        srcAssessment.getPassingCorrectCount(),
                        now
                );
                case FINAL_BOSS_MODEL -> Assessment.finalBossModel(
                        draft,
                        srcAssessment.getModelSlot(),
                        now
                );
            };
            clonedAssessment = assessmentRepository.save(clonedAssessment);

            List<Question> srcQuestions = questionsByAssessment.getOrDefault(srcAssessment.getId(), List.of());
            for (Question srcQ : srcQuestions) {
                Question clonedQ = questionRepository.save(new Question(
                        clonedAssessment,
                        srcQ.getQuestionType(),
                        srcQ.getQuestionText(),
                        srcQ.getDisplayOrder(),
                        now
                ));
                List<QuestionOption> srcOpts = optionsByQuestion.getOrDefault(srcQ.getId(), List.of());
                List<QuestionOption> clonedOpts = new ArrayList<>(srcOpts.size());
                for (QuestionOption srcOpt : srcOpts) {
                    clonedOpts.add(new QuestionOption(
                            clonedQ,
                            srcOpt.getOptionText(),
                            srcOpt.isCorrect(),
                            srcOpt.getDisplayOrder()
                    ));
                }
                questionOptionRepository.saveAll(clonedOpts);
            }
        }

        return draft;
    }

    private static AssessmentDetailResponse toAssessmentDto(
            Assessment assessment,
            Map<Long, List<Question>> questionsByAssessment,
            Map<Long, List<QuestionOption>> optionsByQuestion
    ) {
        List<Question> questions = questionsByAssessment.getOrDefault(assessment.getId(), List.of());
        List<QuestionResponse> questionDtos = questions.stream()
                .map(q -> {
                    List<QuestionOptionResponse> optDtos = optionsByQuestion.getOrDefault(q.getId(), List.of())
                            .stream()
                            .map(o -> new QuestionOptionResponse(
                                    o.getId(),
                                    o.getOptionText(),
                                    o.isCorrect(),
                                    Byte.toUnsignedInt(o.getDisplayOrder())
                            ))
                            .toList();
                    return new QuestionResponse(
                            q.getId(),
                            q.getQuestionType(),
                            q.getQuestionText(),
                            q.getDisplayOrder(),
                            optDtos
                    );
                })
                .toList();

        return new AssessmentDetailResponse(
                assessment.getId(),
                assessment.getAssessmentType(),
                assessment.getLesson() != null ? assessment.getLesson().getId() : null,
                assessment.getLessonKey(),
                assessment.getModelSlot() != null ? Byte.toUnsignedInt(assessment.getModelSlot()) : null,
                assessment.getPassingCorrectCount(),
                questionDtos
        );
    }
}
