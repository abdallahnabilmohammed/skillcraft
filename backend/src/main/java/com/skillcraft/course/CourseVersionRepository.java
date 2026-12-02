package com.skillcraft.course;

import com.skillcraft.user.AccountStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CourseVersionRepository extends JpaRepository<CourseVersion, Long> {

    @EntityGraph(attributePaths = {"course", "course.instructor", "category", "courseImageMedia", "reviewedByAdmin"})
    Optional<CourseVersion> findDetailedById(Long id);

    @EntityGraph(attributePaths = {"course", "category", "courseImageMedia"})
    List<CourseVersion> findByIdIn(Collection<Long> ids);

    @EntityGraph(attributePaths = {"course", "course.instructor", "category", "courseImageMedia", "reviewedByAdmin"})
    Optional<CourseVersion> findDetailedByIdAndCourseId(Long id, Long courseId);

    @EntityGraph(attributePaths = {"category", "courseImageMedia", "reviewedByAdmin"})
    List<CourseVersion> findByCourseIdOrderByVersionNumberDesc(Long courseId);

    @EntityGraph(attributePaths = {"course", "course.instructor", "category", "courseImageMedia", "reviewedByAdmin"})
    List<CourseVersion> findDetailedByCourseIdOrderByVersionNumberDesc(Long courseId);

    @EntityGraph(attributePaths = {"course", "category", "courseImageMedia"})
    List<CourseVersion> findByCourseIdInOrderByCourseIdAscVersionNumberDesc(Collection<Long> courseIds);

    Optional<CourseVersion> findByCourseIdAndApprovalStatus(Long courseId, CourseVersionApprovalStatus approvalStatus);

    boolean existsByCourseIdAndApprovalStatusIn(Long courseId, Collection<CourseVersionApprovalStatus> statuses);

    @Query("SELECT COALESCE(MAX(cv.versionNumber), 0) FROM CourseVersion cv WHERE cv.course.id = :courseId")
    int findMaxVersionNumberByCourseId(@Param("courseId") Long courseId);

    @EntityGraph(attributePaths = {"course", "course.instructor", "category", "courseImageMedia"})
    Page<CourseVersion> findByApprovalStatusOrderBySubmittedAtAsc(CourseVersionApprovalStatus approvalStatus, Pageable pageable);

    @Query(
            value = """
                    SELECT cv
                      FROM CourseVersion cv
                      JOIN FETCH cv.course c
                      JOIN FETCH c.instructor i
                      JOIN FETCH cv.category cat
                      LEFT JOIN FETCH cv.courseImageMedia img
                     WHERE c.publicationStatus = :pubStatus
                       AND c.currentPublishedVersionId = cv.id
                       AND cv.approvalStatus = :approvalStatus
                       AND i.accountStatus = :instructorStatus
                       AND (:categoryId IS NULL OR cat.id = :categoryId)
                       AND (:categorySlug IS NULL OR cat.slug = :categorySlug)
                       AND (:difficulty IS NULL OR cv.difficultyLevel = :difficulty)
                       AND (:q IS NULL
                            OR LOWER(cv.name) LIKE :q ESCAPE '\\'
                            OR LOWER(cv.description) LIKE :q ESCAPE '\\'
                            OR LOWER(i.displayName) LIKE :q ESCAPE '\\')
                    """,
            countQuery = """
                    SELECT COUNT(cv)
                      FROM CourseVersion cv
                      JOIN cv.course c
                      JOIN c.instructor i
                      JOIN cv.category cat
                     WHERE c.publicationStatus = :pubStatus
                       AND c.currentPublishedVersionId = cv.id
                       AND cv.approvalStatus = :approvalStatus
                       AND i.accountStatus = :instructorStatus
                       AND (:categoryId IS NULL OR cat.id = :categoryId)
                       AND (:categorySlug IS NULL OR cat.slug = :categorySlug)
                       AND (:difficulty IS NULL OR cv.difficultyLevel = :difficulty)
                       AND (:q IS NULL
                            OR LOWER(cv.name) LIKE :q ESCAPE '\\'
                            OR LOWER(cv.description) LIKE :q ESCAPE '\\'
                            OR LOWER(i.displayName) LIKE :q ESCAPE '\\')
                    """
    )
    Page<CourseVersion> searchPublishedCourses(
            @Param("pubStatus") CoursePublicationStatus pubStatus,
            @Param("approvalStatus") CourseVersionApprovalStatus approvalStatus,
            @Param("instructorStatus") AccountStatus instructorStatus,
            @Param("categoryId") Integer categoryId,
            @Param("categorySlug") String categorySlug,
            @Param("difficulty") Byte difficulty,
            @Param("q") String q,
            Pageable pageable
    );

    @Query("""
            SELECT cv
              FROM CourseVersion cv
              JOIN FETCH cv.course c
              JOIN FETCH c.instructor i
              JOIN FETCH cv.category cat
              LEFT JOIN FETCH cv.courseImageMedia img
             WHERE c.id = :courseId
               AND c.publicationStatus = com.skillcraft.course.CoursePublicationStatus.PUBLISHED
               AND c.currentPublishedVersionId = cv.id
               AND cv.approvalStatus = com.skillcraft.course.CourseVersionApprovalStatus.APPROVED_PUBLISHED
               AND i.accountStatus = com.skillcraft.user.AccountStatus.ACTIVE
            """)
    Optional<CourseVersion> findPublishedDetailByCourseId(@Param("courseId") Long courseId);

    @Query("""
            SELECT COUNT(cv) > 0
              FROM CourseVersion cv
              JOIN cv.course c
              JOIN c.instructor i
             WHERE cv.courseImageMedia.id = :mediaFileId
               AND c.publicationStatus = com.skillcraft.course.CoursePublicationStatus.PUBLISHED
               AND c.currentPublishedVersionId = cv.id
               AND cv.approvalStatus = com.skillcraft.course.CourseVersionApprovalStatus.APPROVED_PUBLISHED
               AND i.accountStatus = com.skillcraft.user.AccountStatus.ACTIVE
            """)
    boolean isPublicPublishedCourseImage(@Param("mediaFileId") Long mediaFileId);
}
