package com.skillcraft.admin.dto;

import java.time.Instant;

public record InstructorApplicationSummary(
        Long applicationId,
        Long instructorUserId,
        String displayName,
        String email,
        boolean emailVerified,
        Instant submittedAt
) {
}
