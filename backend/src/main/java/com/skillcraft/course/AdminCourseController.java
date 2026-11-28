package com.skillcraft.course;

import com.skillcraft.common.PageResponse;
import com.skillcraft.course.dto.AdminCourseSubmissionSummaryResponse;
import com.skillcraft.course.dto.CourseVersionDetailResponse;
import com.skillcraft.course.dto.RejectCourseSubmissionRequest;
import com.skillcraft.security.SkillCraftPrincipal;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/course-submissions")
@PreAuthorize("hasRole('ADMIN')")
public class AdminCourseController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AdminCourseApprovalService approvalService;

    public AdminCourseController(AdminCourseApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<AdminCourseSubmissionSummaryResponse>> listPendingSubmissions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        return ResponseEntity.ok(approvalService.listPendingSubmissions(pageable));
    }

    @GetMapping("/{versionId}")
    public ResponseEntity<CourseVersionDetailResponse> getSubmissionDetail(@PathVariable Long versionId) {
        return ResponseEntity.ok(approvalService.getSubmissionDetail(versionId));
    }

    @PostMapping("/{versionId}/approve")
    public ResponseEntity<CourseVersionDetailResponse> approveSubmission(
            @PathVariable Long versionId,
            @AuthenticationPrincipal SkillCraftPrincipal principal
    ) {
        return ResponseEntity.ok(approvalService.approveSubmission(versionId, principal.userId()));
    }

    @PostMapping("/{versionId}/reject")
    public ResponseEntity<CourseVersionDetailResponse> rejectSubmission(
            @PathVariable Long versionId,
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @Valid @RequestBody RejectCourseSubmissionRequest request
    ) {
        return ResponseEntity.ok(approvalService.rejectSubmission(versionId, principal.userId(), request.reason()));
    }

    private static int clampSize(int size) {
        if (size < 1) {
            return 20;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
