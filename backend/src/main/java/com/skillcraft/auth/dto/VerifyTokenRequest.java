package com.skillcraft.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record VerifyTokenRequest(
        @NotBlank(message = "Verification token is required.")
        String token
) {
}
