package com.skillcraft.learning;

import com.skillcraft.learning.dto.AssessmentSubmissionResult;
import com.skillcraft.learning.dto.ClassroomCourseView;
import com.skillcraft.learning.dto.StudentAssessmentView;
import com.skillcraft.learning.dto.SubmitAssessmentRequest;
import com.skillcraft.learning.dto.VideoCompletionResult;
import com.skillcraft.security.SkillCraftPrincipal;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/learning/courses/{courseId}")
@PreAuthorize("hasRole('STUDENT')")
public class ClassroomController {

    private final ClassroomLearningService classroomLearningService;

    public ClassroomController(ClassroomLearningService classroomLearningService) {
        this.classroomLearningService = classroomLearningService;
    }

    @GetMapping
    public ResponseEntity<ClassroomCourseView> getClassroom(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(classroomLearningService.getClassroom(principal.userId(), courseId));
    }

    @PostMapping("/lessons/{lessonKey}/video-complete")
    public ResponseEntity<VideoCompletionResult> markVideoCompleted(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable UUID lessonKey
    ) {
        return ResponseEntity.ok(classroomLearningService.markVideoCompleted(principal.userId(), courseId, lessonKey));
    }

    @GetMapping("/lessons/{lessonKey}/check")
    public ResponseEntity<StudentAssessmentView> getLessonCheck(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable UUID lessonKey
    ) {
        return ResponseEntity.ok(classroomLearningService.getLessonCheck(principal.userId(), courseId, lessonKey));
    }

    @PostMapping("/lessons/{lessonKey}/check/submit")
    public ResponseEntity<AssessmentSubmissionResult> submitLessonCheck(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable UUID lessonKey,
            @Valid @RequestBody SubmitAssessmentRequest request
    ) {
        return ResponseEntity.ok(classroomLearningService.submitLessonCheck(
                principal.userId(), courseId, lessonKey, request
        ));
    }

    @GetMapping("/lessons/{lessonKey}/exercise")
    public ResponseEntity<StudentAssessmentView> getLessonExercise(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable UUID lessonKey
    ) {
        return ResponseEntity.ok(classroomLearningService.getLessonExercise(principal.userId(), courseId, lessonKey));
    }

    @PostMapping("/lessons/{lessonKey}/exercise/submit")
    public ResponseEntity<AssessmentSubmissionResult> submitLessonExercise(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable UUID lessonKey,
            @Valid @RequestBody SubmitAssessmentRequest request
    ) {
        return ResponseEntity.ok(classroomLearningService.submitLessonExercise(
                principal.userId(), courseId, lessonKey, request
        ));
    }
}
