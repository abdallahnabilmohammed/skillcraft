package com.skillcraft.course.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record FinalBossConfigResponse(
        int questionsPerModel,
        BigDecimal passingPercentage,
        Instant updatedAt
) {
}
