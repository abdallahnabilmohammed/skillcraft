package com.skillcraft.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RequestEmailChangeRequest(
        @NotBlank(message = "New email address is required.")
        @Email(message = "Please enter a valid email address.")
        @Size(max = 255, message = "Email address must not exceed 255 characters.")
        String newEmail
) {
}
