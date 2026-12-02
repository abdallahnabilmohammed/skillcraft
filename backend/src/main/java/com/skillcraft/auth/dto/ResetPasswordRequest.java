package com.skillcraft.auth.dto;

import com.skillcraft.common.validation.MaxUtf8Bytes;
import com.skillcraft.security.PasswordPolicy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "Reset token is required.")
        String token,

        @NotBlank(message = "New password is required.")
        @Size(min = PasswordPolicy.MIN_PASSWORD_LENGTH, max = PasswordPolicy.MAX_PASSWORD_UTF8_BYTES,
                message = "Password must be between 8 and 72 characters long.")
        @MaxUtf8Bytes(value = PasswordPolicy.MAX_PASSWORD_UTF8_BYTES,
                message = "Password must not exceed 72 UTF-8 bytes.")
        String newPassword,

        @NotBlank(message = "Password confirmation is required.")
        @MaxUtf8Bytes(value = PasswordPolicy.MAX_PASSWORD_UTF8_BYTES,
                message = "Password confirmation must not exceed 72 UTF-8 bytes.")
        String newPasswordConfirmation
) {
}
