package com.skillcraft.gradebook;

import com.skillcraft.gradebook.dto.EditGradeRequest;
import com.skillcraft.gradebook.dto.StudentGradebookResponse;
import com.skillcraft.security.SkillCraftPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/instructor")
@PreAuthorize("hasRole('INSTRUCTOR')")
public class InstructorGradebookController {

    private final InstructorGradebookService gradebookService;

    public InstructorGradebookController(InstructorGradebookService gradebookService) {
        this.gradebookService = gradebookService;
    }

    @GetMapping("/courses/{courseId}/enrollments/{enrollmentId}/grades")
    public ResponseEntity<StudentGradebookResponse> getStudentGradebook(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long enrollmentId
    ) {
        return ResponseEntity.ok(gradebookService.getStudentGradebook(principal.userId(), courseId, enrollmentId));
    }

    @PutMapping("/attempts/{attemptId}/grade")
    public ResponseEntity<StudentGradebookResponse> editAttemptGrade(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long attemptId,
            @Valid @RequestBody EditGradeRequest request
    ) {
        return ResponseEntity.ok(gradebookService.editAttemptGrade(principal.userId(), attemptId, request));
    }
}
