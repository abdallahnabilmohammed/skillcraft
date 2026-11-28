package com.skillcraft.gradebook.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record GradeAuditLogResponse(
        Long id,
        Long attemptId,
        Long actorUserId,
        String actorName,
        int oldCorrectCount,
        int newCorrectCount,
        BigDecimal oldScorePercentage,
        BigDecimal newScorePercentage,
        boolean oldPassed,
        boolean newPassed,
        String reason,
        Instant createdAt
) {
}
