package com.skillcraft.rating;

import com.skillcraft.rating.dto.CourseRatingResponse;
import com.skillcraft.rating.dto.SubmitCourseRatingRequest;
import com.skillcraft.security.SkillCraftPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/courses/{courseId}/rating")
@PreAuthorize("hasRole('STUDENT')")
public class CourseRatingController {

    private final CourseRatingService courseRatingService;

    public CourseRatingController(CourseRatingService courseRatingService) {
        this.courseRatingService = courseRatingService;
    }

    @PostMapping
    public ResponseEntity<CourseRatingResponse> submitRating(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId,
            @Valid @RequestBody SubmitCourseRatingRequest request
    ) {
        CourseRatingResponse created = courseRatingService.submitRating(principal.userId(), courseId, request.rating());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<CourseRatingResponse> getMyRating(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long courseId
    ) {
        return ResponseEntity.ok(courseRatingService.getMyRating(principal.userId(), courseId));
    }
}
