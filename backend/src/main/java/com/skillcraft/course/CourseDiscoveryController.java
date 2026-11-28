package com.skillcraft.course;

import com.skillcraft.common.PageResponse;
import com.skillcraft.course.dto.CategoryResponse;
import com.skillcraft.course.dto.CourseCatalogItemResponse;
import com.skillcraft.course.dto.PublicCourseDetailResponse;
import com.skillcraft.security.SkillCraftPrincipal;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CourseDiscoveryController {

    private static final int MAX_PAGE_SIZE = 100;

    private final CourseDiscoveryService discoveryService;

    public CourseDiscoveryController(CourseDiscoveryService discoveryService) {
        this.discoveryService = discoveryService;
    }

    @GetMapping("/categories")
    public ResponseEntity<List<CategoryResponse>> listCategories() {
        return ResponseEntity.ok(discoveryService.listActiveCategories());
    }

    @GetMapping("/courses")
    public ResponseEntity<PageResponse<CourseCatalogItemResponse>> searchPublishedCourses(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer categoryId,
            @RequestParam(required = false) String categorySlug,
            @RequestParam(required = false) Integer difficultyLevel,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal SkillCraftPrincipal principal
    ) {
        Sort sortSpec = switch (sort) {
            case "title" -> Sort.by(Sort.Direction.ASC, "name");
            case "rating" -> Sort.by(Sort.Direction.DESC, "course.averageRating")
                    .and(Sort.by(Sort.Direction.DESC, "course.publishedAt"));
            case "difficulty_asc" -> Sort.by(Sort.Direction.ASC, "difficultyLevel")
                    .and(Sort.by(Sort.Direction.ASC, "name"));
            default -> Sort.by(Sort.Direction.DESC, "course.publishedAt");
        };

        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size), sortSpec);
        return ResponseEntity.ok(discoveryService.searchPublishedCourses(
                q, categoryId, categorySlug, difficultyLevel, pageable, principal
        ));
    }

    @GetMapping("/courses/{courseId}")
    public ResponseEntity<PublicCourseDetailResponse> getPublishedCourseDetail(
            @PathVariable Long courseId,
            @AuthenticationPrincipal SkillCraftPrincipal principal
    ) {
        return ResponseEntity.ok(discoveryService.getPublishedCourseDetail(courseId, principal));
    }

    private static int clampSize(int size) {
        if (size < 1) {
            return 20;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
