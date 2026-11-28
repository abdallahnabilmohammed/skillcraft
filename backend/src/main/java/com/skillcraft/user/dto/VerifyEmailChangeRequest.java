package com.skillcraft.user.dto;

import jakarta.validation.constraints.NotBlank;

public record VerifyEmailChangeRequest(
        @NotBlank(message = "Verification token is required.")
        String token
) {
}
