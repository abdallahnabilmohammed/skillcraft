package com.skillcraft.enrollment.dto;

import jakarta.validation.constraints.Size;

public record RejectEnrollmentRequest(
        @Size(max = 500) String notes
) {
}
