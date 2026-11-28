package com.skillcraft.learning.dto;

public record StudentOptionView(
        Long optionId,
        String optionText,
        int displayOrder
) {
}
