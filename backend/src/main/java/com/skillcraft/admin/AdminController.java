package com.skillcraft.admin;

import com.skillcraft.admin.dto.AdminStatsResponse;
import com.skillcraft.admin.dto.AdminUserSummary;
import com.skillcraft.admin.dto.InstructorApplicationSummary;
import com.skillcraft.admin.dto.RejectApplicationRequest;
import com.skillcraft.common.MessageResponse;
import com.skillcraft.common.PageResponse;
import com.skillcraft.security.SkillCraftPrincipal;
import com.skillcraft.user.AccountStatus;
import com.skillcraft.user.UserRole;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AdminUserService adminUserService;

    public AdminController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping("/stats")
    public ResponseEntity<AdminStatsResponse> getStats() {
        return ResponseEntity.ok(adminUserService.getStats());
    }

    @GetMapping("/instructor-applications")
    public ResponseEntity<PageResponse<InstructorApplicationSummary>> listPendingInstructorApplications(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        return ResponseEntity.ok(adminUserService.listPendingInstructorApplications(pageable));
    }

    @PostMapping("/instructor-applications/{id}/approve")
    public ResponseEntity<MessageResponse> approveInstructorApplication(
            @PathVariable Long id,
            @AuthenticationPrincipal SkillCraftPrincipal principal
    ) {
        adminUserService.approveInstructorApplication(id, principal.userId());
        return ResponseEntity.ok(new MessageResponse("Instructor application approved successfully."));
    }

    @PostMapping("/instructor-applications/{id}/reject")
    public ResponseEntity<MessageResponse> rejectInstructorApplication(
            @PathVariable Long id,
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @Valid @RequestBody RejectApplicationRequest request
    ) {
        adminUserService.rejectInstructorApplication(id, principal.userId(), request.reason());
        return ResponseEntity.ok(new MessageResponse("Instructor application rejected."));
    }

    @GetMapping("/users")
    public ResponseEntity<PageResponse<AdminUserSummary>> listUsers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UserRole role,
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                clampSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        return ResponseEntity.ok(adminUserService.listUsers(q, role, status, pageable));
    }

    @PostMapping("/users/{id}/deactivate")
    public ResponseEntity<MessageResponse> deactivateUser(
            @PathVariable Long id,
            @AuthenticationPrincipal SkillCraftPrincipal principal
    ) {
        adminUserService.deactivateUser(id, principal.userId());
        return ResponseEntity.ok(new MessageResponse("User account deactivated successfully."));
    }

    @PostMapping("/users/{id}/reactivate")
    public ResponseEntity<MessageResponse> reactivateUser(
            @PathVariable Long id,
            @AuthenticationPrincipal SkillCraftPrincipal principal
    ) {
        adminUserService.reactivateUser(id, principal.userId());
        return ResponseEntity.ok(new MessageResponse("User account reactivated successfully."));
    }

    private static int clampSize(int size) {
        if (size < 1) {
            return 20;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
