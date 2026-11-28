package com.skillcraft.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank(message = "Current password is required.")
        String currentPassword,

        @NotBlank(message = "New password is required.")
        @Size(min = 8, max = 128, message = "New password must be at least 8 characters long.")
        String newPassword,

        @NotBlank(message = "Password confirmation is required.")
        String newPasswordConfirmation
) {
}
