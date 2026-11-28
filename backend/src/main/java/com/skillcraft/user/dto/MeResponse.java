package com.skillcraft.user.dto;

import com.skillcraft.user.AccountStatus;
import com.skillcraft.user.InstructorApprovalStatus;
import com.skillcraft.user.UserRole;
import java.time.Instant;
import java.util.UUID;

public record MeResponse(
        Long userId,
        String displayName,
        String email,
        UserRole role,
        boolean emailVerified,
        AccountStatus accountStatus,
        UUID avatarPublicId,
        String pendingEmailChange,
        // Student-specific (null for non-students; profileLevel is null before 1st completion per D8)
        Integer completedCoursesCount,
        Byte profileLevel,
        Long cumulativeXp,
        // Instructor-specific (null for non-instructors)
        String bio,
        InstructorApprovalStatus instructorApprovalStatus,
        String latestRejectionReason,
        Instant createdAt
) {
}
