package com.skillcraft.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @NotBlank(message = "Display name is required.")
        @Size(max = 120, message = "Display name must not exceed 120 characters.")
        String displayName,

        @Size(max = 500, message = "Bio must not exceed 500 characters.")
        String bio
) {
}
