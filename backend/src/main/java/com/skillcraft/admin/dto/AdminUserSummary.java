package com.skillcraft.admin.dto;

import com.skillcraft.user.AccountStatus;
import com.skillcraft.user.InstructorApprovalStatus;
import com.skillcraft.user.UserRole;
import java.time.Instant;

public record AdminUserSummary(
        Long userId,
        String displayName,
        String email,
        UserRole role,
        boolean emailVerified,
        AccountStatus accountStatus,
        InstructorApprovalStatus instructorApprovalStatus,
        Instant createdAt
) {
}
