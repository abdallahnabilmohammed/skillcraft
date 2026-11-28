package com.skillcraft.course.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record UpsertFinalBossConfigRequest(
        @NotNull @Min(1) Integer questionsPerModel,
        @NotNull @DecimalMin(value = "0.01") @DecimalMax(value = "100.00") BigDecimal passingPercentage
) {
}
