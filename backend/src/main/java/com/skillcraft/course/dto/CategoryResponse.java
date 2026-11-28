package com.skillcraft.course.dto;

import com.skillcraft.course.Category;

public record CategoryResponse(
        Integer id,
        String slug,
        String name,
        String description,
        short displayOrder
) {
    public static CategoryResponse from(Category c) {
        return new CategoryResponse(c.getId(), c.getSlug(), c.getName(), c.getDescription(), c.getDisplayOrder());
    }
}
