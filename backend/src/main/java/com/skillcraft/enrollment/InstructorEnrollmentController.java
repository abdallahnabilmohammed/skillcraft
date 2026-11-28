package com.skillcraft.enrollment;

import com.skillcraft.common.MessageResponse;
import com.skillcraft.common.PageResponse;
import com.skillcraft.enrollment.dto.EnrollmentHistoryItemResponse;
import com.skillcraft.enrollment.dto.InstructorCourseStudentSummary;
import com.skillcraft.enrollment.dto.InstructorEnrollmentRequestSummary;
import com.skillcraft.enrollment.dto.RejectEnrollmentRequest;
import com.skillcraft.security.SkillCraftPrincipal;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping("/api/v1/instructor")
@PreAuthorize("hasRole('INSTRUCTOR')")
public class InstructorEnrollmentController {

    private static final int MAX_PAGE_SIZE = 100;

    private final InstructorEnrollmentService enrollmentService;

    public InstructorEnrollmentController(InstructorEnrollmentService enrollmentService) {
        this.enrollmentService = enrollmentService;
    }

    @GetMapping("/enrollment-requests")
    public ResponseEntity<PageResponse<InstructorEnrollmentRequestSummary>> listPendingRequests(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @RequestParam(required = false) Long courseId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        return ResponseEntity.ok(enrollmentService.listPendingRequests(principal.userId(), courseId, pageable));
    }

    @PostMapping("/enrollment-requests/{enrollmentId}/approve")
    public ResponseEntity<MessageResponse> approveRequest(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long enrollmentId
    ) {
        enrollmentService.approveEnrollmentRequest(principal.userId(), enrollmentId);
        return ResponseEntity.ok(new MessageResponse("Enrollment request approved successfully."));
    }

    @PostMapping("/enrollment-requests/{enrollmentId}/reject")
    public ResponseEntity<MessageResponse> rejectRequest(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long enrollmentId,
            @Valid @RequestBody(required = false) RejectEnrollmentRequest request
    ) {
        String notes = request != null ? request.notes() : null;
        enrollmentService.rejectEnrollmentRequest(principal.userId(), enrollmentId, notes);
        return ResponseEntity.ok(new MessageResponse("Enrollment request declined."));
    }

    @GetMapping("/courses/{courseId}/students")
    public ResponseEntity<PageResponse<InstructorCourseStudentSummary>> listCourseStudents(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @RequestParam(required = false) EnrollmentStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        return ResponseEntity.ok(enrollmentService.listCourseStudents(principal.userId(), courseId, status, pageable));
    }

    @GetMapping("/enrollments/{enrollmentId}/history")
    public ResponseEntity<List<EnrollmentHistoryItemResponse>> getEnrollmentHistory(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long enrollmentId
    ) {
        return ResponseEntity.ok(enrollmentService.getEnrollmentHistory(principal.userId(), enrollmentId));
    }

    private static int clampSize(int size) {
        if (size < 1) {
            return 20;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
