package com.skillcraft.course;

import com.skillcraft.common.LikePatternUtil;
import com.skillcraft.common.PageResponse;
import com.skillcraft.course.dto.CategoryResponse;
import com.skillcraft.course.dto.CourseCatalogItemResponse;
import com.skillcraft.course.dto.PublicCourseDetailResponse;
import com.skillcraft.course.dto.PublicLessonSummaryResponse;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.security.SkillCraftPrincipal;
import com.skillcraft.user.AccountStatus;
import com.skillcraft.user.InstructorProfile;
import com.skillcraft.user.InstructorProfileRepository;
import com.skillcraft.user.UserRole;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CourseDiscoveryService {

    private final CategoryRepository categoryRepository;
    private final CourseVersionRepository courseVersionRepository;
    private final LessonRepository lessonRepository;
    private final LearningMaterialRepository learningMaterialRepository;
    private final FavoriteCourseRepository favoriteCourseRepository;
    private final InstructorProfileRepository instructorProfileRepository;

    public CourseDiscoveryService(
            CategoryRepository categoryRepository,
            CourseVersionRepository courseVersionRepository,
            LessonRepository lessonRepository,
            LearningMaterialRepository learningMaterialRepository,
            FavoriteCourseRepository favoriteCourseRepository,
            InstructorProfileRepository instructorProfileRepository
    ) {
        this.categoryRepository = categoryRepository;
        this.courseVersionRepository = courseVersionRepository;
        this.lessonRepository = lessonRepository;
        this.learningMaterialRepository = learningMaterialRepository;
        this.favoriteCourseRepository = favoriteCourseRepository;
        this.instructorProfileRepository = instructorProfileRepository;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listActiveCategories() {
        return categoryRepository.findByActiveTrueOrderByDisplayOrderAsc().stream()
                .map(CategoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<CourseCatalogItemResponse> searchPublishedCourses(
            String q,
            Integer categoryId,
            String categorySlug,
            Integer difficultyLevel,
            Pageable pageable,
            SkillCraftPrincipal principal
    ) {
        String normalizedQuery = LikePatternUtil.toLowerContainsPattern(q);
        String normalizedSlug = (categorySlug == null || categorySlug.isBlank()) ? null : categorySlug.trim();
        Byte difficultyByte = null;
        if (difficultyLevel != null) {
            if (difficultyLevel < 1 || difficultyLevel > 5) {
                throw DomainExceptions.badRequest("INVALID_DIFFICULTY", "Difficulty level must be between 1 and 5.");
            }
            difficultyByte = difficultyLevel.byteValue();
        }

        Page<CourseVersion> page = courseVersionRepository.searchPublishedCourses(
                CoursePublicationStatus.PUBLISHED,
                CourseVersionApprovalStatus.APPROVED_PUBLISHED,
                AccountStatus.ACTIVE,
                categoryId,
                normalizedSlug,
                difficultyByte,
                normalizedQuery,
                pageable
        );

        return PageResponse.from(mapCatalogPage(page, principal));
    }

    @Transactional(readOnly = true)
    public PublicCourseDetailResponse getPublishedCourseDetail(Long courseId, SkillCraftPrincipal principal) {
        CourseVersion version = courseVersionRepository.findPublishedDetailByCourseId(courseId)
                .orElseThrow(() -> DomainExceptions.notFound("COURSE_NOT_FOUND", "Published course not found."));

        Course course = version.getCourse();
        List<Lesson> lessons = lessonRepository.findByCourseVersionIdOrderByDisplayOrderAsc(version.getId());
        int materialCount = Math.toIntExact(learningMaterialRepository.countByCourseVersionId(version.getId()));

        String instructorBio = instructorProfileRepository.findById(course.getInstructor().getId())
                .map(InstructorProfile::getBio)
                .orElse(null);

        boolean favorited = principal != null
                && principal.role() == UserRole.STUDENT
                && favoriteCourseRepository.existsByIdStudentIdAndIdCourseId(principal.userId(), course.getId());

        List<PublicLessonSummaryResponse> syllabus = lessons.stream()
                .map(l -> new PublicLessonSummaryResponse(
                        l.getLessonKey(),
                        l.getTitle(),
                        l.getDescription(),
                        l.getDisplayOrder(),
                        l.getVideoSourceType()
                ))
                .toList();

        return new PublicCourseDetailResponse(
                course.getId(),
                version.getVersionNumber(),
                version.getName(),
                version.getDescription(),
                CategoryResponse.from(version.getCategory()),
                version.getTargetAudience(),
                Byte.toUnsignedInt(version.getDifficultyLevel()),
                version.getCourseImageMedia() != null
                        ? "/api/v1/media/files/" + version.getCourseImageMedia().getPublicId()
                        : null,
                course.getInstructor().getId(),
                course.getInstructor().getDisplayName(),
                instructorBio,
                lessons.size(),
                materialCount,
                version.getTotalRequiredLessonXp(),
                course.getAverageRating(),
                course.getRatingCount(),
                course.getPublishedAt(),
                favorited,
                syllabus
        );
    }

    Page<CourseCatalogItemResponse> mapCatalogPage(Page<CourseVersion> page, SkillCraftPrincipal principal) {
        List<CourseVersion> versions = page.getContent();
        if (versions.isEmpty()) {
            return page.map(v -> null);
        }

        List<Long> versionIds = versions.stream().map(CourseVersion::getId).toList();
        Map<Long, Long> lessonCounts = new HashMap<>();
        for (Object[] row : lessonRepository.countLessonsByVersionIds(versionIds)) {
            lessonCounts.put((Long) row[0], (Long) row[1]);
        }

        Set<Long> favoritedIds = Collections.emptySet();
        if (principal != null && principal.role() == UserRole.STUDENT) {
            List<Long> courseIds = versions.stream().map(v -> v.getCourse().getId()).toList();
            favoritedIds = favoriteCourseRepository.findFavoritedCourseIds(principal.userId(), courseIds);
        }

        Set<Long> finalFavoritedIds = favoritedIds;
        return page.map(v -> {
            Course c = v.getCourse();
            return new CourseCatalogItemResponse(
                    c.getId(),
                    v.getVersionNumber(),
                    v.getName(),
                    v.getDescription(),
                    CategoryResponse.from(v.getCategory()),
                    v.getTargetAudience(),
                    Byte.toUnsignedInt(v.getDifficultyLevel()),
                    v.getCourseImageMedia() != null
                            ? "/api/v1/media/files/" + v.getCourseImageMedia().getPublicId()
                            : null,
                    c.getInstructor().getId(),
                    c.getInstructor().getDisplayName(),
                    lessonCounts.getOrDefault(v.getId(), 0L),
                    v.getTotalRequiredLessonXp(),
                    c.getAverageRating(),
                    c.getRatingCount(),
                    c.getPublishedAt(),
                    finalFavoritedIds.contains(c.getId())
            );
        });
    }
}
