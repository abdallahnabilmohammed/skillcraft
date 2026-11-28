package com.skillcraft.enrollment;

import com.skillcraft.common.PageResponse;
import com.skillcraft.enrollment.dto.StudentEnrollmentResponse;
import com.skillcraft.security.SkillCraftPrincipal;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@PreAuthorize("hasRole('STUDENT')")
public class StudentEnrollmentController {

    private static final int MAX_PAGE_SIZE = 100;

    private final StudentEnrollmentService enrollmentService;

    public StudentEnrollmentController(StudentEnrollmentService enrollmentService) {
        this.enrollmentService = enrollmentService;
    }

    @PostMapping("/enrollments/{courseId}")
    public ResponseEntity<StudentEnrollmentResponse> requestEnrollment(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(enrollmentService.requestEnrollment(principal.userId(), courseId));
    }

    @GetMapping("/enrollments/{courseId}")
    public ResponseEntity<StudentEnrollmentResponse> getEnrollment(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(enrollmentService.getEnrollmentForCourse(principal.userId(), courseId));
    }

    @DeleteMapping("/enrollments/{courseId}/request")
    public ResponseEntity<StudentEnrollmentResponse> cancelPendingRequest(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(enrollmentService.cancelPendingRequest(principal.userId(), courseId));
    }

    @PostMapping("/enrollments/{courseId}/start")
    public ResponseEntity<StudentEnrollmentResponse> startAdventure(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(enrollmentService.startAdventure(principal.userId(), courseId));
    }

    @PostMapping("/enrollments/{courseId}/unenroll")
    public ResponseEntity<StudentEnrollmentResponse> unenroll(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(enrollmentService.unenroll(principal.userId(), courseId));
    }

    @GetMapping("/adventures")
    public ResponseEntity<PageResponse<StudentEnrollmentResponse>> listMyAdventures(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        return ResponseEntity.ok(enrollmentService.listMyAdventures(principal.userId(), pageable));
    }

    @GetMapping("/enrollment-requests")
    public ResponseEntity<PageResponse<StudentEnrollmentResponse>> listMyEnrollmentRequests(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        return ResponseEntity.ok(enrollmentService.listMyEnrollmentRequests(principal.userId(), pageable));
    }

    @GetMapping("/completed-adventures")
    public ResponseEntity<PageResponse<StudentEnrollmentResponse>> listCompletedAdventures(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        return ResponseEntity.ok(enrollmentService.listCompletedAdventures(principal.userId(), pageable));
    }

    private static int clampSize(int size) {
        if (size < 1) {
            return 20;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
