package com.skillcraft.course;

import com.skillcraft.common.MessageResponse;
import com.skillcraft.common.PageResponse;
import com.skillcraft.course.dto.CourseCatalogItemResponse;
import com.skillcraft.security.SkillCraftPrincipal;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/favorites")
@PreAuthorize("hasRole('STUDENT')")
public class FavoriteCourseController {

    private static final int MAX_PAGE_SIZE = 100;

    private final FavoriteCourseService favoriteCourseService;

    public FavoriteCourseController(FavoriteCourseService favoriteCourseService) {
        this.favoriteCourseService = favoriteCourseService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<CourseCatalogItemResponse>> listFavorites(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        return ResponseEntity.ok(favoriteCourseService.listFavorites(principal, pageable));
    }

    @PostMapping("/{courseId}")
    public ResponseEntity<MessageResponse> addFavorite(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        favoriteCourseService.addFavorite(principal.userId(), courseId);
        return ResponseEntity.ok(new MessageResponse("Course added to favorites."));
    }

    @DeleteMapping("/{courseId}")
    public ResponseEntity<MessageResponse> removeFavorite(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        favoriteCourseService.removeFavorite(principal.userId(), courseId);
        return ResponseEntity.ok(new MessageResponse("Course removed from favorites."));
    }

    private static int clampSize(int size) {
        if (size < 1) {
            return 20;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
