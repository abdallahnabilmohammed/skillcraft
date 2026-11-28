package com.skillcraft.course;

import com.skillcraft.common.MessageResponse;
import com.skillcraft.common.PageResponse;
import com.skillcraft.course.dto.CourseVersionDetailResponse;
import com.skillcraft.course.dto.CreateCourseRequest;
import com.skillcraft.course.dto.CreateLearningMaterialRequest;
import com.skillcraft.course.dto.InstructorCourseSummaryResponse;
import com.skillcraft.course.dto.MediaUploadResponse;
import com.skillcraft.course.dto.ReorderItemsRequest;
import com.skillcraft.course.dto.UpdateCourseVersionMetadataRequest;
import com.skillcraft.course.dto.UpdateLearningMaterialRequest;
import com.skillcraft.course.dto.UpsertFinalBossConfigRequest;
import com.skillcraft.course.dto.UpsertFinalBossModelRequest;
import com.skillcraft.course.dto.UpsertLessonCheckRequest;
import com.skillcraft.course.dto.UpsertLessonExerciseRequest;
import com.skillcraft.course.dto.UpsertLessonRequest;
import com.skillcraft.media.MediaCategory;
import com.skillcraft.security.SkillCraftPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/instructor")
@PreAuthorize("hasRole('INSTRUCTOR')")
public class InstructorCourseController {

    private static final int MAX_PAGE_SIZE = 100;

    private final InstructorCourseService instructorCourseService;

    public InstructorCourseController(InstructorCourseService instructorCourseService) {
        this.instructorCourseService = instructorCourseService;
    }

    @GetMapping("/courses")
    public ResponseEntity<PageResponse<InstructorCourseSummaryResponse>> listMyCourses(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        return ResponseEntity.ok(instructorCourseService.listMyCourses(principal.userId(), pageable));
    }

    @PostMapping("/courses")
    public ResponseEntity<CourseVersionDetailResponse> createDraftCourse(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @Valid @RequestBody CreateCourseRequest request
    ) {
        CourseVersionDetailResponse created = instructorCourseService.createDraftCourse(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @DeleteMapping("/courses/{courseId}")
    public ResponseEntity<MessageResponse> deleteDraftCourse(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        instructorCourseService.deleteDraftCourse(principal.userId(), courseId);
        return ResponseEntity.ok(new MessageResponse("Draft course deleted successfully."));
    }

    @PostMapping("/courses/{courseId}/unpublish")
    public ResponseEntity<MessageResponse> unpublishCourse(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        instructorCourseService.unpublishCourse(principal.userId(), courseId);
        return ResponseEntity.ok(new MessageResponse("Course unpublished successfully."));
    }

    @PostMapping("/courses/{courseId}/republish")
    public ResponseEntity<MessageResponse> republishCourse(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        instructorCourseService.republishCourse(principal.userId(), courseId);
        return ResponseEntity.ok(new MessageResponse("Course republished successfully."));
    }

    @GetMapping("/courses/{courseId}/versions")
    public ResponseEntity<List<CourseVersionDetailResponse>> listVersions(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(instructorCourseService.listCourseVersions(principal.userId(), courseId));
    }

    @PostMapping("/courses/{courseId}/versions")
    public ResponseEntity<CourseVersionDetailResponse> createUpdateDraftVersion(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        CourseVersionDetailResponse draft = instructorCourseService.createNewUpdateDraftVersion(principal.userId(), courseId);
        return ResponseEntity.status(HttpStatus.CREATED).body(draft);
    }

    @GetMapping("/courses/{courseId}/versions/{versionId}")
    public ResponseEntity<CourseVersionDetailResponse> getVersion(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId
    ) {
        return ResponseEntity.ok(instructorCourseService.getVersionDetail(principal.userId(), courseId, versionId));
    }

    @PutMapping("/courses/{courseId}/versions/{versionId}")
    public ResponseEntity<CourseVersionDetailResponse> updateMetadata(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @Valid @RequestBody UpdateCourseVersionMetadataRequest request
    ) {
        return ResponseEntity.ok(instructorCourseService.updateVersionMetadata(
                principal.userId(), courseId, versionId, request
        ));
    }

    @DeleteMapping("/courses/{courseId}/versions/{versionId}")
    public ResponseEntity<MessageResponse> deleteDraftProposalVersion(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId
    ) {
        instructorCourseService.deleteDraftProposalVersion(principal.userId(), courseId, versionId);
        return ResponseEntity.ok(new MessageResponse("Draft update version deleted successfully."));
    }

    @PostMapping(value = "/courses/{courseId}/versions/{versionId}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CourseVersionDetailResponse> uploadCourseImage(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.ok(instructorCourseService.uploadAndAttachCourseImage(
                principal.userId(), courseId, versionId, file
        ));
    }

    @PostMapping(value = "/media/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MediaUploadResponse> uploadMedia(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @RequestParam MediaCategory category,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(instructorCourseService.uploadInstructorMedia(principal.userId(), file, category));
    }

    @PostMapping("/courses/{courseId}/versions/{versionId}/lessons")
    public ResponseEntity<CourseVersionDetailResponse> addLesson(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @Valid @RequestBody UpsertLessonRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(instructorCourseService.addLesson(principal.userId(), courseId, versionId, request));
    }

    @PutMapping("/courses/{courseId}/versions/{versionId}/lessons/{lessonId}")
    public ResponseEntity<CourseVersionDetailResponse> updateLesson(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @PathVariable Long lessonId,
            @Valid @RequestBody UpsertLessonRequest request
    ) {
        return ResponseEntity.ok(instructorCourseService.updateLesson(
                principal.userId(), courseId, versionId, lessonId, request
        ));
    }

    @DeleteMapping("/courses/{courseId}/versions/{versionId}/lessons/{lessonId}")
    public ResponseEntity<CourseVersionDetailResponse> deleteLesson(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @PathVariable Long lessonId
    ) {
        return ResponseEntity.ok(instructorCourseService.deleteLesson(
                principal.userId(), courseId, versionId, lessonId
        ));
    }

    @PutMapping("/courses/{courseId}/versions/{versionId}/lessons/reorder")
    public ResponseEntity<CourseVersionDetailResponse> reorderLessons(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @Valid @RequestBody ReorderItemsRequest request
    ) {
        return ResponseEntity.ok(instructorCourseService.reorderLessons(
                principal.userId(), courseId, versionId, request
        ));
    }

    @PutMapping("/courses/{courseId}/versions/{versionId}/lessons/{lessonId}/check")
    public ResponseEntity<CourseVersionDetailResponse> upsertLessonCheck(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @PathVariable Long lessonId,
            @Valid @RequestBody UpsertLessonCheckRequest request
    ) {
        return ResponseEntity.ok(instructorCourseService.upsertLessonCheck(
                principal.userId(), courseId, versionId, lessonId, request
        ));
    }

    @PutMapping("/courses/{courseId}/versions/{versionId}/lessons/{lessonId}/exercise")
    public ResponseEntity<CourseVersionDetailResponse> upsertLessonExercise(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @PathVariable Long lessonId,
            @Valid @RequestBody UpsertLessonExerciseRequest request
    ) {
        return ResponseEntity.ok(instructorCourseService.upsertLessonExercise(
                principal.userId(), courseId, versionId, lessonId, request
        ));
    }

    @PostMapping("/courses/{courseId}/versions/{versionId}/materials")
    public ResponseEntity<CourseVersionDetailResponse> addMaterial(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @Valid @RequestBody CreateLearningMaterialRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(instructorCourseService.addLearningMaterial(principal.userId(), courseId, versionId, request));
    }

    @PutMapping("/courses/{courseId}/versions/{versionId}/materials/{materialId}")
    public ResponseEntity<CourseVersionDetailResponse> updateMaterial(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @PathVariable Long materialId,
            @Valid @RequestBody UpdateLearningMaterialRequest request
    ) {
        return ResponseEntity.ok(instructorCourseService.updateLearningMaterial(
                principal.userId(), courseId, versionId, materialId, request
        ));
    }

    @DeleteMapping("/courses/{courseId}/versions/{versionId}/materials/{materialId}")
    public ResponseEntity<CourseVersionDetailResponse> deleteMaterial(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @PathVariable Long materialId
    ) {
        return ResponseEntity.ok(instructorCourseService.deleteLearningMaterial(
                principal.userId(), courseId, versionId, materialId
        ));
    }

    @PutMapping("/courses/{courseId}/versions/{versionId}/final-boss/config")
    public ResponseEntity<CourseVersionDetailResponse> upsertFinalBossConfig(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @Valid @RequestBody UpsertFinalBossConfigRequest request
    ) {
        return ResponseEntity.ok(instructorCourseService.upsertFinalBossConfig(
                principal.userId(), courseId, versionId, request
        ));
    }

    @PutMapping("/courses/{courseId}/versions/{versionId}/final-boss/models/{slot}")
    public ResponseEntity<CourseVersionDetailResponse> upsertFinalBossModel(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId,
            @PathVariable int slot,
            @Valid @RequestBody UpsertFinalBossModelRequest request
    ) {
        return ResponseEntity.ok(instructorCourseService.upsertFinalBossModel(
                principal.userId(), courseId, versionId, slot, request
        ));
    }

    @PostMapping("/courses/{courseId}/versions/{versionId}/submit")
    public ResponseEntity<CourseVersionDetailResponse> submitForApproval(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long versionId
    ) {
        return ResponseEntity.ok(instructorCourseService.submitVersionForApproval(
                principal.userId(), courseId, versionId
        ));
    }

    private static int clampSize(int size) {
        if (size < 1) {
            return 20;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
