package com.skillcraft.course;

import com.skillcraft.common.PageResponse;
import com.skillcraft.course.dto.CourseVersionDetailResponse;
import com.skillcraft.course.dto.CreateCourseRequest;
import com.skillcraft.course.dto.CreateLearningMaterialRequest;
import com.skillcraft.course.dto.InstructorCourseSummaryResponse;
import com.skillcraft.course.dto.MediaUploadResponse;
import com.skillcraft.course.dto.QuestionInput;
import com.skillcraft.course.dto.QuestionOptionInput;
import com.skillcraft.course.dto.ReorderItemsRequest;
import com.skillcraft.course.dto.UpdateCourseVersionMetadataRequest;
import com.skillcraft.course.dto.UpdateLearningMaterialRequest;
import com.skillcraft.course.dto.UpsertFinalBossConfigRequest;
import com.skillcraft.course.dto.UpsertFinalBossModelRequest;
import com.skillcraft.course.dto.UpsertLessonCheckRequest;
import com.skillcraft.course.dto.UpsertLessonExerciseRequest;
import com.skillcraft.course.dto.UpsertLessonRequest;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.media.MediaCategory;
import com.skillcraft.media.MediaFile;
import com.skillcraft.media.MediaFileRepository;
import com.skillcraft.media.MediaService;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class InstructorCourseService {

    private static final int REORDER_OFFSET = 100_000;
    private static final List<CourseVersionApprovalStatus> OPEN_PROPOSAL_STATUSES = List.of(
            CourseVersionApprovalStatus.DRAFT,
            CourseVersionApprovalStatus.PENDING,
            CourseVersionApprovalStatus.REJECTED
    );

    private final CourseRepository courseRepository;
    private final CourseVersionRepository courseVersionRepository;
    private final CategoryRepository categoryRepository;
    private final LessonRepository lessonRepository;
    private final LearningMaterialRepository learningMaterialRepository;
    private final FinalBossConfigRepository finalBossConfigRepository;
    private final AssessmentRepository assessmentRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final MediaFileRepository mediaFileRepository;
    private final MediaService mediaService;
    private final UserRepository userRepository;
    private final ExternalVideoUrlParser externalVideoUrlParser;
    private final CourseSubmissionValidator submissionValidator;
    private final CourseVersionSnapshotService snapshotService;
    private final CourseLifecycleCascadeService cascadeService;

    public InstructorCourseService(
            CourseRepository courseRepository,
            CourseVersionRepository courseVersionRepository,
            CategoryRepository categoryRepository,
            LessonRepository lessonRepository,
            LearningMaterialRepository learningMaterialRepository,
            FinalBossConfigRepository finalBossConfigRepository,
            AssessmentRepository assessmentRepository,
            QuestionRepository questionRepository,
            QuestionOptionRepository questionOptionRepository,
            MediaFileRepository mediaFileRepository,
            MediaService mediaService,
            UserRepository userRepository,
            ExternalVideoUrlParser externalVideoUrlParser,
            CourseSubmissionValidator submissionValidator,
            CourseVersionSnapshotService snapshotService,
            CourseLifecycleCascadeService cascadeService
    ) {
        this.courseRepository = courseRepository;
        this.courseVersionRepository = courseVersionRepository;
        this.categoryRepository = categoryRepository;
        this.lessonRepository = lessonRepository;
        this.learningMaterialRepository = learningMaterialRepository;
        this.finalBossConfigRepository = finalBossConfigRepository;
        this.assessmentRepository = assessmentRepository;
        this.questionRepository = questionRepository;
        this.questionOptionRepository = questionOptionRepository;
        this.mediaFileRepository = mediaFileRepository;
        this.mediaService = mediaService;
        this.userRepository = userRepository;
        this.externalVideoUrlParser = externalVideoUrlParser;
        this.submissionValidator = submissionValidator;
        this.snapshotService = snapshotService;
        this.cascadeService = cascadeService;
    }

    @Transactional(readOnly = true)
    public PageResponse<InstructorCourseSummaryResponse> listMyCourses(Long instructorId, Pageable pageable) {
        Page<Course> coursePage = courseRepository.findByInstructorIdOrderByUpdatedAtDesc(instructorId, pageable);
        List<Long> courseIds = coursePage.getContent().stream().map(Course::getId).toList();
        if (courseIds.isEmpty()) {
            return PageResponse.from(coursePage.map(c -> null));
        }

        List<CourseVersion> versions = courseVersionRepository
                .findByCourseIdInOrderByCourseIdAscVersionNumberDesc(courseIds);
        Map<Long, CourseVersion> latestByCourseId = new HashMap<>();
        for (CourseVersion v : versions) {
            latestByCourseId.putIfAbsent(v.getCourse().getId(), v);
        }

        List<Long> latestVersionIds = latestByCourseId.values().stream().map(CourseVersion::getId).toList();
        Map<Long, Long> lessonCounts = new HashMap<>();
        if (!latestVersionIds.isEmpty()) {
            for (Object[] row : lessonRepository.countLessonsByVersionIds(latestVersionIds)) {
                lessonCounts.put((Long) row[0], (Long) row[1]);
            }
        }

        Page<InstructorCourseSummaryResponse> mapped = coursePage.map(course -> {
            CourseVersion latest = latestByCourseId.get(course.getId());
            String imageUrl = (latest != null && latest.getCourseImageMedia() != null)
                    ? "/api/v1/media/files/" + latest.getCourseImageMedia().getPublicId()
                    : null;
            return new InstructorCourseSummaryResponse(
                    course.getId(),
                    course.getPublicationStatus(),
                    course.isHasEverBeenPublished(),
                    course.getCurrentPublishedVersionId(),
                    latest != null ? latest.getId() : null,
                    latest != null ? latest.getVersionNumber() : 0,
                    latest != null ? latest.getApprovalStatus() : null,
                    latest != null ? latest.getName() : "",
                    latest != null ? latest.getCategory().getName() : "",
                    latest != null ? Byte.toUnsignedInt(latest.getDifficultyLevel()) : 1,
                    imageUrl,
                    course.getAverageRating(),
                    course.getRatingCount(),
                    latest != null ? lessonCounts.getOrDefault(latest.getId(), 0L) : 0L,
                    course.getPublishedAt(),
                    course.getUnpublishedAt(),
                    course.getUpdatedAt()
            );
        });
        return PageResponse.from(mapped);
    }

    @Transactional
    public CourseVersionDetailResponse createDraftCourse(Long instructorId, CreateCourseRequest request) {
        Instant now = Instant.now();
        User instructor = userRepository.findById(instructorId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "Instructor account not found."));
        Category category = requireActiveCategory(request.categoryId());

        Course course = courseRepository.save(new Course(instructor, now));
        CourseVersion v1 = courseVersionRepository.save(new CourseVersion(
                course,
                1,
                request.name(),
                request.description(),
                category,
                request.targetAudience(),
                request.difficultyLevel().byteValue(),
                null,
                0,
                now
        ));

        return snapshotService.toDetailResponse(v1);
    }

    @Transactional(readOnly = true)
    public List<CourseVersionDetailResponse> listCourseVersions(Long instructorId, Long courseId) {
        requireOwnedCourse(courseId, instructorId);
        List<CourseVersion> versions = courseVersionRepository.findByCourseIdOrderByVersionNumberDesc(courseId);
        List<CourseVersionDetailResponse> results = new ArrayList<>(versions.size());
        for (CourseVersion v : versions) {
            CourseVersion detailed = courseVersionRepository.findDetailedById(v.getId()).orElse(v);
            results.add(snapshotService.toDetailResponse(detailed));
        }
        return results;
    }

    @Transactional(readOnly = true)
    public CourseVersionDetailResponse getVersionDetail(Long instructorId, Long courseId, Long versionId) {
        CourseVersion version = requireOwnedVersion(courseId, versionId, instructorId);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public MediaUploadResponse uploadInstructorMedia(Long instructorId, MultipartFile file, MediaCategory category) {
        if (category == MediaCategory.PROFILE_IMAGE) {
            throw DomainExceptions.badRequest("INVALID_MEDIA_CATEGORY", "Use the profile avatar endpoint for profile images.");
        }
        User instructor = userRepository.findById(instructorId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "Instructor account not found."));
        MediaFile saved = mediaService.upload(file, category, instructor);
        return MediaUploadResponse.from(saved);
    }

    @Transactional
    public CourseVersionDetailResponse updateVersionMetadata(
            Long instructorId,
            Long courseId,
            Long versionId,
            UpdateCourseVersionMetadataRequest request
    ) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);
        Category category = requireActiveCategory(request.categoryId());

        version.updateMetadata(
                request.name(),
                request.description(),
                category,
                request.targetAudience(),
                request.difficultyLevel().byteValue(),
                now
        );
        version.getCourse().touch(now);
        courseVersionRepository.save(version);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse uploadAndAttachCourseImage(
            Long instructorId,
            Long courseId,
            Long versionId,
            MultipartFile file
    ) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);
        MediaFile image = mediaService.upload(file, MediaCategory.COURSE_IMAGE, version.getCourse().getInstructor());
        version.setCourseImageMedia(image, now);
        version.getCourse().touch(now);
        courseVersionRepository.save(version);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse addLesson(
            Long instructorId,
            Long courseId,
            Long versionId,
            UpsertLessonRequest request
    ) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);
        int nextOrder = lessonRepository.findMaxDisplayOrderByCourseVersionId(version.getId()) + 1;

        Lesson lesson = buildLesson(version, null, request, nextOrder, instructorId, now);
        lessonRepository.save(lesson);

        refreshTotalRequiredLessonXp(version, now);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse updateLesson(
            Long instructorId,
            Long courseId,
            Long versionId,
            Long lessonId,
            UpsertLessonRequest request
    ) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);
        Lesson lesson = lessonRepository.findDetailedByIdAndCourseVersionId(lessonId, version.getId())
                .orElseThrow(() -> DomainExceptions.notFound("LESSON_NOT_FOUND", "Lesson not found in this course version."));

        lesson.updateTitleAndDescription(request.title(), request.description(), now);
        applyVideoSource(lesson, request, instructorId, now);
        lessonRepository.save(lesson);
        version.getCourse().touch(now);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse deleteLesson(
            Long instructorId,
            Long courseId,
            Long versionId,
            Long lessonId
    ) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);
        Lesson lesson = lessonRepository.findDetailedByIdAndCourseVersionId(lessonId, version.getId())
                .orElseThrow(() -> DomainExceptions.notFound("LESSON_NOT_FOUND", "Lesson not found in this course version."));

        // D2: Disallow deleting lessons that existed in the currently published version
        Long publishedVersionId = version.getCourse().getCurrentPublishedVersionId();
        if (publishedVersionId != null && !publishedVersionId.equals(version.getId())) {
            boolean existedInPublished = lessonRepository
                    .findByCourseVersionIdOrderByDisplayOrderAsc(publishedVersionId)
                    .stream()
                    .anyMatch(l -> l.getLessonKey().equals(lesson.getLessonKey()));
            if (existedInPublished) {
                throw DomainExceptions.conflict(
                        "PUBLISHED_LESSON_DELETION_FORBIDDEN",
                        "Lessons from a previously published version cannot be deleted."
                );
            }
        }

        deleteLessonAssessments(lesson.getId());
        lessonRepository.delete(lesson);
        lessonRepository.flush();

        compactLessonOrders(version.getId(), now);
        refreshTotalRequiredLessonXp(version, now);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse reorderLessons(
            Long instructorId,
            Long courseId,
            Long versionId,
            ReorderItemsRequest request
    ) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);
        List<Lesson> existing = lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(version.getId());
        Map<Long, Lesson> byId = existing.stream().collect(Collectors.toMap(Lesson::getId, l -> l));

        validatePermutation(request.orderedIds(), byId.keySet(), "lesson");

        // Two-pass update to avoid unique constraint collision on (course_version_id, display_order)
        for (int i = 0; i < existing.size(); i++) {
            existing.get(i).setDisplayOrder(REORDER_OFFSET + i + 1, now);
        }
        lessonRepository.saveAll(existing);
        lessonRepository.flush();

        int order = 1;
        for (Long id : request.orderedIds()) {
            byId.get(id).setDisplayOrder(order++, now);
        }
        lessonRepository.saveAll(existing);
        lessonRepository.flush();

        version.getCourse().touch(now);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse addLearningMaterial(
            Long instructorId,
            Long courseId,
            Long versionId,
            CreateLearningMaterialRequest request
    ) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);
        MediaFile media = requireOwnedMedia(request.mediaPublicId(), instructorId, MediaCategory.LEARNING_MATERIAL);

        int nextOrder = learningMaterialRepository.findMaxDisplayOrderByCourseVersionId(version.getId()) + 1;
        learningMaterialRepository.save(new LearningMaterial(
                version,
                request.title(),
                request.description(),
                media,
                nextOrder,
                now
        ));
        version.getCourse().touch(now);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse updateLearningMaterial(
            Long instructorId,
            Long courseId,
            Long versionId,
            Long materialId,
            UpdateLearningMaterialRequest request
    ) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);
        LearningMaterial material = learningMaterialRepository
                .findDetailedByIdAndCourseVersionId(materialId, version.getId())
                .orElseThrow(() -> DomainExceptions.notFound("MATERIAL_NOT_FOUND", "Learning material not found."));

        material.updateMetadata(request.title(), request.description());
        learningMaterialRepository.save(material);
        version.getCourse().touch(now);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse deleteLearningMaterial(
            Long instructorId,
            Long courseId,
            Long versionId,
            Long materialId
    ) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);
        LearningMaterial material = learningMaterialRepository
                .findDetailedByIdAndCourseVersionId(materialId, version.getId())
                .orElseThrow(() -> DomainExceptions.notFound("MATERIAL_NOT_FOUND", "Learning material not found."));

        learningMaterialRepository.delete(material);
        learningMaterialRepository.flush();

        compactMaterialOrders(version.getId());
        version.getCourse().touch(now);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse upsertLessonCheck(
            Long instructorId,
            Long courseId,
            Long versionId,
            Long lessonId,
            UpsertLessonCheckRequest request
    ) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);
        Lesson lesson = lessonRepository.findDetailedByIdAndCourseVersionId(lessonId, version.getId())
                .orElseThrow(() -> DomainExceptions.notFound("LESSON_NOT_FOUND", "Lesson not found in this course version."));

        if (request.questions().size() != CourseSubmissionValidator.LESSON_CHECK_QUESTION_COUNT) {
            throw DomainExceptions.badRequest("INVALID_LESSON_CHECK_QUESTIONS", "Lesson Check must contain exactly 5 questions.");
        }
        validateQuestionInputs(request.questions());

        Assessment check = assessmentRepository
                .findByLessonIdAndAssessmentType(lesson.getId(), AssessmentType.LESSON_CHECK)
                .orElseGet(() -> assessmentRepository.save(Assessment.lessonCheck(version, lesson, now)));

        check.touch(now);
        assessmentRepository.save(check);
        replaceAssessmentQuestions(check, request.questions(), now);
        version.getCourse().touch(now);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse upsertLessonExercise(
            Long instructorId,
            Long courseId,
            Long versionId,
            Long lessonId,
            UpsertLessonExerciseRequest request
    ) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);
        Lesson lesson = lessonRepository.findDetailedByIdAndCourseVersionId(lessonId, version.getId())
                .orElseThrow(() -> DomainExceptions.notFound("LESSON_NOT_FOUND", "Lesson not found in this course version."));

        if (request.passingCorrectCount() > request.questions().size()) {
            throw DomainExceptions.badRequest(
                    "INVALID_EXERCISE_THRESHOLD",
                    "Exercise passing threshold cannot exceed the number of exercise questions."
            );
        }
        validateQuestionInputs(request.questions());

        // FR-LEARN-07 / D2: Published exercise thresholds cannot be modified in v2+
        Long publishedVersionId = version.getCourse().getCurrentPublishedVersionId();
        if (publishedVersionId != null && !publishedVersionId.equals(version.getId())) {
            Optional<Assessment> publishedExercise = assessmentRepository
                    .findByCourseVersionIdAndLessonKeyAndAssessmentType(
                            publishedVersionId,
                            lesson.getLessonKey(),
                            AssessmentType.LESSON_EXERCISE
                    );
            if (publishedExercise.isPresent()
                    && !publishedExercise.get().getPassingCorrectCount().equals(request.passingCorrectCount())) {
                throw DomainExceptions.conflict(
                        "EXERCISE_THRESHOLD_IMMUTABLE",
                        "The passing threshold of a previously published lesson exercise cannot be changed."
                );
            }
        }

        Assessment exercise = assessmentRepository
                .findByLessonIdAndAssessmentType(lesson.getId(), AssessmentType.LESSON_EXERCISE)
                .orElseGet(() -> Assessment.lessonExercise(version, lesson, request.passingCorrectCount(), now));
        exercise.updatePassingCorrectCount(request.passingCorrectCount(), now);
        exercise = assessmentRepository.save(exercise);

        replaceAssessmentQuestions(exercise, request.questions(), now);
        version.getCourse().touch(now);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse upsertFinalBossConfig(
            Long instructorId,
            Long courseId,
            Long versionId,
            UpsertFinalBossConfigRequest request
    ) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);

        FinalBossConfig config = finalBossConfigRepository.findById(version.getId())
                .orElseGet(() -> new FinalBossConfig(
                        version,
                        request.questionsPerModel(),
                        request.passingPercentage(),
                        now
                ));
        config.update(request.questionsPerModel(), request.passingPercentage(), now);
        finalBossConfigRepository.save(config);

        version.getCourse().touch(now);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse upsertFinalBossModel(
            Long instructorId,
            Long courseId,
            Long versionId,
            int modelSlot,
            UpsertFinalBossModelRequest request
    ) {
        if (modelSlot < 1 || modelSlot > 3) {
            throw DomainExceptions.badRequest("INVALID_MODEL_SLOT", "Final Boss model slot must be 1, 2, or 3.");
        }
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);
        validateQuestionInputs(request.questions());

        Optional<FinalBossConfig> cfgOpt = finalBossConfigRepository.findById(version.getId());
        if (cfgOpt.isPresent() && request.questions().size() != cfgOpt.get().getQuestionsPerModel()) {
            throw DomainExceptions.badRequest(
                    "FINAL_BOSS_MODEL_QUESTION_COUNT_MISMATCH",
                    "Final Boss model " + modelSlot + " must contain exactly "
                            + cfgOpt.get().getQuestionsPerModel() + " questions to match Final Boss configuration."
            );
        }

        byte slotByte = (byte) modelSlot;
        Assessment model = assessmentRepository
                .findByCourseVersionIdAndAssessmentTypeAndModelSlot(version.getId(), AssessmentType.FINAL_BOSS_MODEL, slotByte)
                .orElseGet(() -> assessmentRepository.save(Assessment.finalBossModel(version, slotByte, now)));

        model.touch(now);
        assessmentRepository.save(model);
        replaceAssessmentQuestions(model, request.questions(), now);
        version.getCourse().touch(now);
        return snapshotService.toDetailResponse(version);
    }

    @Transactional
    public CourseVersionDetailResponse submitVersionForApproval(Long instructorId, Long courseId, Long versionId) {
        Instant now = Instant.now();
        CourseVersion version = requireEditableOwnedVersion(courseId, versionId, instructorId);

        int totalRequiredXp = submissionValidator.validateForSubmissionOrApproval(version);
        version.submitForApproval(totalRequiredXp, now);
        version.getCourse().touch(now);
        courseVersionRepository.save(version);
        return snapshotService.toDetailResponse(version);
    }

    /**
     * D2: Creates a new editable v2+ DRAFT proposal cloned from the current published version.
     */
    @Transactional
    public CourseVersionDetailResponse createNewUpdateDraftVersion(Long instructorId, Long courseId) {
        Instant now = Instant.now();
        Course course = requireOwnedCourse(courseId, instructorId);

        if (!course.isHasEverBeenPublished() || course.getCurrentPublishedVersionId() == null) {
            throw DomainExceptions.conflict(
                    "COURSE_NOT_PUBLISHED",
                    "Only courses that have been published can create an update version."
            );
        }
        if (courseVersionRepository.existsByCourseIdAndApprovalStatusIn(course.getId(), OPEN_PROPOSAL_STATUSES)) {
            throw DomainExceptions.conflict(
                    "OPEN_PROPOSAL_EXISTS",
                    "An editable, pending, or rejected update version already exists for this course."
            );
        }

        CourseVersion published = courseVersionRepository.findDetailedById(course.getCurrentPublishedVersionId())
                .orElseThrow(() -> DomainExceptions.notFound("PUBLISHED_VERSION_NOT_FOUND", "Current published version not found."));
        int nextVersionNumber = courseVersionRepository.findMaxVersionNumberByCourseId(course.getId()) + 1;

        CourseVersion draft = snapshotService.cloneToNewDraftVersion(published, nextVersionNumber, now);
        course.touch(now);
        courseRepository.save(course);
        return snapshotService.toDetailResponse(draft);
    }

    /**
     * P3-C4: Only DRAFT_ONLY courses (never published, single DRAFT version) may be deleted.
     */
    @Transactional
    public void deleteDraftCourse(Long instructorId, Long courseId) {
        Course course = requireOwnedCourse(courseId, instructorId);
        if (course.getPublicationStatus() != CoursePublicationStatus.DRAFT_ONLY || course.isHasEverBeenPublished()) {
            throw DomainExceptions.conflict(
                    "COURSE_DELETION_FORBIDDEN",
                    "Only never-published draft courses can be deleted."
            );
        }

        List<CourseVersion> versions = courseVersionRepository.findByCourseIdOrderByVersionNumberDesc(course.getId());
        if (versions.size() != 1 || versions.get(0).getApprovalStatus() != CourseVersionApprovalStatus.DRAFT) {
            throw DomainExceptions.conflict(
                    "COURSE_DELETION_FORBIDDEN",
                    "Only courses with a single unsubmitted DRAFT version can be deleted."
            );
        }

        deleteVersionTree(versions.get(0));
        courseRepository.delete(course);
    }

    /**
     * P3-C4: Only unsubmitted DRAFT v2+ proposals may be deleted.
     */
    @Transactional
    public void deleteDraftProposalVersion(Long instructorId, Long courseId, Long versionId) {
        CourseVersion version = requireOwnedVersion(courseId, versionId, instructorId);
        if (version.getApprovalStatus() != CourseVersionApprovalStatus.DRAFT || version.getVersionNumber() <= 1) {
            throw DomainExceptions.conflict(
                    "VERSION_DELETION_FORBIDDEN",
                    "Only unsubmitted draft update proposals (v2+) can be deleted."
            );
        }
        deleteVersionTree(version);
    }

    /**
     * FR-COURSE-07: Unpublish a currently PUBLISHED course and auto-reject all PENDING enrollments.
     */
    @Transactional
    public void unpublishCourse(Long instructorId, Long courseId) {
        Instant now = Instant.now();
        Course course = requireOwnedCourse(courseId, instructorId);
        if (course.getPublicationStatus() != CoursePublicationStatus.PUBLISHED) {
            throw DomainExceptions.conflict("COURSE_NOT_PUBLISHED", "Only currently published courses can be unpublished.");
        }

        CourseVersion published = courseVersionRepository.findDetailedById(course.getCurrentPublishedVersionId())
                .orElseThrow(() -> DomainExceptions.notFound("PUBLISHED_VERSION_NOT_FOUND", "Current published version not found."));

        course.unpublish(now);
        courseRepository.save(course);
        cascadeService.autoRejectPendingEnrollmentsOnUnpublish(course.getId(), instructorId, published.getName(), now);
    }

    @Transactional
    public void republishCourse(Long instructorId, Long courseId) {
        Instant now = Instant.now();
        Course course = requireOwnedCourse(courseId, instructorId);
        if (course.getPublicationStatus() != CoursePublicationStatus.UNPUBLISHED) {
            throw DomainExceptions.conflict("COURSE_NOT_UNPUBLISHED", "Only unpublished courses can be republished.");
        }

        course.republish(now);
        courseRepository.save(course);
    }

    // ---- Internal helpers ----

    private Course requireOwnedCourse(Long courseId, Long instructorId) {
        Course course = courseRepository.findWithInstructorById(courseId)
                .orElseThrow(() -> DomainExceptions.notFound("COURSE_NOT_FOUND", "Course not found."));
        if (!course.getInstructor().getId().equals(instructorId)) {
            throw DomainExceptions.forbidden("COURSE_OWNERSHIP_REQUIRED", "You do not own this course.");
        }
        return course;
    }

    private CourseVersion requireOwnedVersion(Long courseId, Long versionId, Long instructorId) {
        CourseVersion version = courseVersionRepository.findDetailedByIdAndCourseId(versionId, courseId)
                .orElseThrow(() -> DomainExceptions.notFound("COURSE_VERSION_NOT_FOUND", "Course version not found."));
        if (!version.getCourse().getInstructor().getId().equals(instructorId)) {
            throw DomainExceptions.forbidden("COURSE_OWNERSHIP_REQUIRED", "You do not own this course.");
        }
        return version;
    }

    private CourseVersion requireEditableOwnedVersion(Long courseId, Long versionId, Long instructorId) {
        CourseVersion version = requireOwnedVersion(courseId, versionId, instructorId);
        if (!version.isEditable()) {
            throw DomainExceptions.conflict(
                    "COURSE_VERSION_NOT_EDITABLE",
                    "Only DRAFT or REJECTED course versions can be edited."
            );
        }
        return version;
    }

    private Category requireActiveCategory(Integer categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> DomainExceptions.badRequest("CATEGORY_NOT_FOUND", "Selected category does not exist."));
        if (!category.isActive()) {
            throw DomainExceptions.badRequest("CATEGORY_INACTIVE", "Selected category is not active.");
        }
        return category;
    }

    private MediaFile requireOwnedMedia(UUID publicId, Long instructorId, MediaCategory expectedCategory) {
        if (publicId == null) {
            throw DomainExceptions.badRequest("MEDIA_PUBLIC_ID_REQUIRED", "Uploaded media publicId is required.");
        }
        MediaFile media = mediaFileRepository.findWithUploaderByPublicId(publicId)
                .orElseThrow(() -> DomainExceptions.notFound("MEDIA_NOT_FOUND", "Uploaded media file not found."));
        if (!media.getUploadedBy().getId().equals(instructorId)) {
            throw DomainExceptions.forbidden("MEDIA_OWNERSHIP_REQUIRED", "You can only attach media files you uploaded.");
        }
        if (media.getMediaCategory() != expectedCategory) {
            throw DomainExceptions.badRequest(
                    "MEDIA_CATEGORY_MISMATCH",
                    "Uploaded media must belong to category " + expectedCategory.name() + "."
            );
        }
        return media;
    }

    private Lesson buildLesson(
            CourseVersion version,
            UUID lessonKey,
            UpsertLessonRequest request,
            int displayOrder,
            Long instructorId,
            Instant now
    ) {
        if (request.videoSourceType() == VideoSourceType.UPLOADED_FILE) {
            MediaFile video = requireOwnedMedia(request.videoMediaPublicId(), instructorId, MediaCategory.COURSE_VIDEO);
            return Lesson.withUploadedVideo(version, lessonKey, request.title(), request.description(), displayOrder, video, now);
        }
        ExternalVideoUrlParser.ParsedExternalVideo parsed = externalVideoUrlParser.parse(request.externalVideoUrl());
        return Lesson.withExternalVideo(
                version,
                lessonKey,
                request.title(),
                request.description(),
                displayOrder,
                parsed.provider(),
                parsed.videoId(),
                parsed.embedUrl(),
                now
        );
    }

    private void applyVideoSource(Lesson lesson, UpsertLessonRequest request, Long instructorId, Instant now) {
        if (request.videoSourceType() == VideoSourceType.UPLOADED_FILE) {
            MediaFile video = requireOwnedMedia(request.videoMediaPublicId(), instructorId, MediaCategory.COURSE_VIDEO);
            lesson.setUploadedVideo(video, now);
        } else {
            ExternalVideoUrlParser.ParsedExternalVideo parsed = externalVideoUrlParser.parse(request.externalVideoUrl());
            lesson.setExternalVideo(parsed.provider(), parsed.videoId(), parsed.embedUrl(), now);
        }
    }

    private void refreshTotalRequiredLessonXp(CourseVersion version, Instant now) {
        long lessonCount = lessonRepository.countByCourseVersionId(version.getId());
        version.updateTotalRequiredLessonXp(
                (int) (lessonCount * CourseSubmissionValidator.REQUIRED_LESSON_XP_PER_LESSON),
                now
        );
        version.getCourse().touch(now);
        courseVersionRepository.save(version);
    }

    private void compactLessonOrders(Long versionId, Instant now) {
        List<Lesson> remaining = lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(versionId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setDisplayOrder(REORDER_OFFSET + i + 1, now);
        }
        lessonRepository.saveAll(remaining);
        lessonRepository.flush();

        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setDisplayOrder(i + 1, now);
        }
        lessonRepository.saveAll(remaining);
        lessonRepository.flush();
    }

    private void compactMaterialOrders(Long versionId) {
        List<LearningMaterial> remaining = learningMaterialRepository.findByCourseVersionIdOrderByDisplayOrderAsc(versionId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setDisplayOrder(REORDER_OFFSET + i + 1);
        }
        learningMaterialRepository.saveAll(remaining);
        learningMaterialRepository.flush();

        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setDisplayOrder(i + 1);
        }
        learningMaterialRepository.saveAll(remaining);
        learningMaterialRepository.flush();
    }

    private void replaceAssessmentQuestions(Assessment assessment, List<QuestionInput> inputs, Instant now) {
        List<Question> existingQuestions = questionRepository.findByAssessmentIdOrderByDisplayOrderAsc(assessment.getId());
        if (!existingQuestions.isEmpty()) {
            List<Long> qIds = existingQuestions.stream().map(Question::getId).toList();
            questionOptionRepository.deleteByQuestionIdIn(qIds);
            questionOptionRepository.flush();
            questionRepository.deleteByAssessmentId(assessment.getId());
            questionRepository.flush();
        }

        int qOrder = 1;
        for (QuestionInput qInput : inputs) {
            Question savedQ = questionRepository.save(new Question(
                    assessment,
                    qInput.questionType(),
                    qInput.questionText(),
                    qOrder++,
                    now
            ));
            List<QuestionOption> opts = new ArrayList<>(qInput.options().size());
            byte optOrder = 1;
            for (QuestionOptionInput optInput : qInput.options()) {
                opts.add(new QuestionOption(savedQ, optInput.optionText(), optInput.correct(), optOrder++));
            }
            questionOptionRepository.saveAll(opts);
        }
        questionOptionRepository.flush();
    }

    private void deleteLessonAssessments(Long lessonId) {
        List<Assessment> assessments = assessmentRepository.findByLessonId(lessonId);
        if (assessments.isEmpty()) {
            return;
        }
        List<Long> assessmentIds = assessments.stream().map(Assessment::getId).toList();
        List<Question> questions = questionRepository.findByAssessmentIdInOrderByAssessmentIdAscDisplayOrderAsc(assessmentIds);
        if (!questions.isEmpty()) {
            List<Long> qIds = questions.stream().map(Question::getId).toList();
            questionOptionRepository.deleteByQuestionIdIn(qIds);
            questionOptionRepository.flush();
            questionRepository.deleteByAssessmentIdIn(assessmentIds);
            questionRepository.flush();
        }
        assessmentRepository.deleteAll(assessments);
        assessmentRepository.flush();
    }

    private void deleteVersionTree(CourseVersion version) {
        Long versionId = version.getId();
        List<Assessment> assessments = assessmentRepository.findByCourseVersionId(versionId);
        if (!assessments.isEmpty()) {
            List<Long> assessmentIds = assessments.stream().map(Assessment::getId).toList();
            List<Question> questions = questionRepository
                    .findByAssessmentIdInOrderByAssessmentIdAscDisplayOrderAsc(assessmentIds);
            if (!questions.isEmpty()) {
                List<Long> qIds = questions.stream().map(Question::getId).toList();
                questionOptionRepository.deleteByQuestionIdIn(qIds);
                questionOptionRepository.flush();
                questionRepository.deleteByAssessmentIdIn(assessmentIds);
                questionRepository.flush();
            }
            assessmentRepository.deleteByCourseVersionId(versionId);
            assessmentRepository.flush();
        }

        finalBossConfigRepository.findById(versionId).ifPresent(cfg -> {
            finalBossConfigRepository.delete(cfg);
            finalBossConfigRepository.flush();
        });

        learningMaterialRepository.deleteByCourseVersionId(versionId);
        learningMaterialRepository.flush();

        lessonRepository.deleteByCourseVersionId(versionId);
        lessonRepository.flush();

        courseVersionRepository.delete(version);
        courseVersionRepository.flush();
    }

    private static void validateQuestionInputs(List<QuestionInput> questions) {
        for (int i = 0; i < questions.size(); i++) {
            QuestionInput q = questions.get(i);
            int num = i + 1;
            if (q.questionType() == QuestionType.TRUE_FALSE && q.options().size() != 2) {
                throw DomainExceptions.badRequest(
                        "INVALID_TRUE_FALSE_OPTIONS",
                        "Question #" + num + " (TRUE_FALSE) must have exactly 2 options."
                );
            }
            if (q.questionType() == QuestionType.MULTIPLE_CHOICE && q.options().size() < 2) {
                throw DomainExceptions.badRequest(
                        "INVALID_MCQ_OPTIONS",
                        "Question #" + num + " must have at least 2 options."
                );
            }
            long correctCount = q.options().stream().filter(QuestionOptionInput::correct).count();
            if (correctCount != 1) {
                throw DomainExceptions.badRequest(
                        "SINGLE_CORRECT_OPTION_REQUIRED",
                        "Question #" + num + " must have exactly 1 correct option."
                );
            }
        }
    }

    private static void validatePermutation(List<Long> orderedIds, Set<Long> expectedIds, String label) {
        if (orderedIds.size() != expectedIds.size()) {
            throw DomainExceptions.badRequest(
                    "INVALID_REORDER_IDS",
                    "Reorder list must include every " + label + " ID in this version exactly once."
            );
        }
        Set<Long> seen = new HashSet<>(orderedIds);
        if (seen.size() != expectedIds.size() || !seen.equals(expectedIds)) {
            throw DomainExceptions.badRequest(
                    "INVALID_REORDER_IDS",
                    "Reorder list contains invalid or duplicate " + label + " IDs."
            );
        }
    }
}
