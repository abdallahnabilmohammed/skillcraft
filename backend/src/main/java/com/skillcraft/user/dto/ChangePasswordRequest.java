package com.skillcraft.user.dto;

import com.skillcraft.common.validation.MaxUtf8Bytes;
import com.skillcraft.security.PasswordPolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank(message = "Current password is required.")
        @Size(max = PasswordPolicy.MAX_VERIFICATION_INPUT_CHARS,
                message = "Current password exceeds maximum allowed length.")
        String currentPassword,

        @NotBlank(message = "New password is required.")
        @Size(min = PasswordPolicy.MIN_PASSWORD_LENGTH, max = PasswordPolicy.MAX_PASSWORD_UTF8_BYTES,
                message = "New password must be between 8 and 72 characters long.")
        @MaxUtf8Bytes(value = PasswordPolicy.MAX_PASSWORD_UTF8_BYTES,
                message = "New password must not exceed 72 UTF-8 bytes.")
        String newPassword,

        @NotBlank(message = "Password confirmation is required.")
        @MaxUtf8Bytes(value = PasswordPolicy.MAX_PASSWORD_UTF8_BYTES,
                message = "Password confirmation must not exceed 72 UTF-8 bytes.")
        String newPasswordConfirmation
) {
}
