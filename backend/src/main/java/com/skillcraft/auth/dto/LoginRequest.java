package com.skillcraft.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "Email address is required.")
        @Email(message = "Please enter a valid email address.")
        String email,

        @NotBlank(message = "Password is required.")
        String password,

        // Optional UI role tab (FR-AUTH-17: ignored for authorization; DB role is authoritative)
        String selectedRoleCategory
) {
}
