package com.skillcraft.auth.dto;

import com.skillcraft.user.InstructorApprovalStatus;
import com.skillcraft.user.UserRole;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        Long userId,
        String displayName,
        String email,
        UserRole role,
        InstructorApprovalStatus instructorApprovalStatus
) {
}
