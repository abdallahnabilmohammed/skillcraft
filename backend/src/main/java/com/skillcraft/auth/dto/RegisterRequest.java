package com.skillcraft.auth.dto;

import com.skillcraft.common.validation.MaxUtf8Bytes;
import com.skillcraft.security.PasswordPolicy;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Display name is required.")
        @Size(max = 120, message = "Display name must not exceed 120 characters.")
        String displayName,

        @NotBlank(message = "Email address is required.")
        @Email(message = "Please enter a valid email address.")
        @Size(max = 255, message = "Email address must not exceed 255 characters.")
        String email,

        @NotBlank(message = "Password is required.")
        @Size(min = PasswordPolicy.MIN_PASSWORD_LENGTH, max = PasswordPolicy.MAX_PASSWORD_UTF8_BYTES,
                message = "Password must be between 8 and 72 characters long.")
        @MaxUtf8Bytes(value = PasswordPolicy.MAX_PASSWORD_UTF8_BYTES,
                message = "Password must not exceed 72 UTF-8 bytes.")
        String password,

        @NotBlank(message = "Password confirmation is required.")
        @MaxUtf8Bytes(value = PasswordPolicy.MAX_PASSWORD_UTF8_BYTES,
                message = "Password confirmation must not exceed 72 UTF-8 bytes.")
        String passwordConfirmation
) {
}
