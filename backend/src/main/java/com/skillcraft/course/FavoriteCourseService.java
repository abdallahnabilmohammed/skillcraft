package com.skillcraft.course;

import com.skillcraft.common.PageResponse;
import com.skillcraft.course.dto.CourseCatalogItemResponse;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.security.SkillCraftPrincipal;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FavoriteCourseService {

    private final FavoriteCourseRepository favoriteCourseRepository;
    private final CourseVersionRepository courseVersionRepository;
    private final UserRepository userRepository;
    private final CourseDiscoveryService discoveryService;

    public FavoriteCourseService(
            FavoriteCourseRepository favoriteCourseRepository,
            CourseVersionRepository courseVersionRepository,
            UserRepository userRepository,
            CourseDiscoveryService discoveryService
    ) {
        this.favoriteCourseRepository = favoriteCourseRepository;
        this.courseVersionRepository = courseVersionRepository;
        this.userRepository = userRepository;
        this.discoveryService = discoveryService;
    }

    @Transactional(readOnly = true)
    public PageResponse<CourseCatalogItemResponse> listFavorites(SkillCraftPrincipal principal, Pageable pageable) {
        Page<CourseVersion> page = favoriteCourseRepository
                .findPublishedFavoriteCourseVersions(principal.userId(), pageable);
        return PageResponse.from(discoveryService.mapCatalogPage(page, principal));
    }

    @Transactional
    public void addFavorite(Long studentId, Long courseId) {
        CourseVersion published = courseVersionRepository.findPublishedDetailByCourseId(courseId)
                .orElseThrow(() -> DomainExceptions.notFound("COURSE_NOT_FOUND", "Published course not found."));

        if (favoriteCourseRepository.existsByIdStudentIdAndIdCourseId(studentId, courseId)) {
            return;
        }

        User student = userRepository.findById(studentId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "Student account not found."));
        favoriteCourseRepository.save(new FavoriteCourse(student, published.getCourse(), Instant.now()));
    }

    @Transactional
    public void removeFavorite(Long studentId, Long courseId) {
        favoriteCourseRepository.deleteByIdStudentIdAndIdCourseId(studentId, courseId);
    }
}
