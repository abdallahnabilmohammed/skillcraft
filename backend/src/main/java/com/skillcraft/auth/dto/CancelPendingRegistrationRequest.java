package com.skillcraft.auth.dto;

import jakarta.validation.constraints.Email;

public record CancelPendingRegistrationRequest(
        @Email(message = "Please enter a valid email address.")
        String email,
        String password,
        String token
) {
}
