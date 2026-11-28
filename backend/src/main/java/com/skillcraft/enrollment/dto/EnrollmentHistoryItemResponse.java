package com.skillcraft.enrollment.dto;

import com.skillcraft.enrollment.EnrollmentHistoryEventType;
import java.time.Instant;

public record EnrollmentHistoryItemResponse(
        Long id,
        EnrollmentHistoryEventType eventType,
        Long actorUserId,
        String actorName,
        String notes,
        Instant createdAt
) {
}
