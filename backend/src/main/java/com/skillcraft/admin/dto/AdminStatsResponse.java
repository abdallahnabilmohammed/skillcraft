package com.skillcraft.admin.dto;

public record AdminStatsResponse(
        long totalStudents,
        long totalInstructors,
        long currentlyPublishedCourses
) {
}
