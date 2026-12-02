package com.skillcraft.auth.dto;

import com.skillcraft.security.PasswordPolicy;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record CancelPendingRegistrationRequest(
        @Email(message = "Please enter a valid email address.")
        String email,

        @Size(max = PasswordPolicy.MAX_VERIFICATION_INPUT_CHARS,
                message = "Password exceeds maximum allowed length.")
        String password,

        String token
) {
}
