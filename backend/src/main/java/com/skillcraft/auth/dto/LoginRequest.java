package com.skillcraft.auth.dto;

import com.skillcraft.security.PasswordPolicy;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Email address is required.")
        @Email(message = "Please enter a valid email address.")
        String email,

        @NotBlank(message = "Password is required.")
        @Size(max = PasswordPolicy.MAX_VERIFICATION_INPUT_CHARS,
                message = "Password exceeds maximum allowed length.")
        String password,

        // Optional UI role tab (FR-AUTH-17: ignored for authorization; DB role is authoritative)
        String selectedRoleCategory
) {
}
