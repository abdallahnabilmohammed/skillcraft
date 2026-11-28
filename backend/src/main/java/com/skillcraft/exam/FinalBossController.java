package com.skillcraft.exam;

import com.skillcraft.exam.dto.FinalBossAttemptView;
import com.skillcraft.exam.dto.FinalBossStatusResponse;
import com.skillcraft.exam.dto.FinalBossSubmissionResult;
import com.skillcraft.learning.dto.SubmitAssessmentRequest;
import com.skillcraft.security.SkillCraftPrincipal;
import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/learning/courses/{courseId}/final-boss")
@PreAuthorize("hasRole('STUDENT')")
public class FinalBossController {

    private final FinalBossExamService finalBossExamService;

    public FinalBossController(FinalBossExamService finalBossExamService) {
        this.finalBossExamService = finalBossExamService;
    }

    @GetMapping
    public ResponseEntity<FinalBossStatusResponse> getStatus(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(finalBossExamService.getStatus(principal.userId(), courseId));
    }

    @PostMapping("/start")
    public ResponseEntity<FinalBossAttemptView> startOrResume(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(finalBossExamService.startOrResumeAttempt(principal.userId(), courseId));
    }

    @PostMapping("/attempts/{attemptId}/submit")
    public ResponseEntity<FinalBossSubmissionResult> submitAttempt(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @PathVariable Long attemptId,
            @Valid @RequestBody SubmitAssessmentRequest request
    ) {
        return ResponseEntity.ok(finalBossExamService.submitAttempt(
                principal.userId(), courseId, attemptId, request
        ));
    }
}
