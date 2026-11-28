package com.skillcraft.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "Reset token is required.")
        String token,

        @NotBlank(message = "New password is required.")
        @Size(min = 8, max = 128, message = "Password must be at least 8 characters long.")
        String newPassword,

        @NotBlank(message = "Password confirmation is required.")
        String newPasswordConfirmation
) {
}
