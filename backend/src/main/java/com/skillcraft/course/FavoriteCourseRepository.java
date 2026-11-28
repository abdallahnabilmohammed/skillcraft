package com.skillcraft.course;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FavoriteCourseRepository extends JpaRepository<FavoriteCourse, FavoriteCourseId> {

    boolean existsByIdStudentIdAndIdCourseId(Long studentId, Long courseId);

    void deleteByIdStudentIdAndIdCourseId(Long studentId, Long courseId);

    @Query("SELECT f.id.courseId FROM FavoriteCourse f WHERE f.id.studentId = :studentId AND f.id.courseId IN :courseIds")
    Set<Long> findFavoritedCourseIds(@Param("studentId") Long studentId, @Param("courseIds") Collection<Long> courseIds);

    @Query(
            value = """
                    SELECT cv
                      FROM FavoriteCourse f
                      JOIN f.course c
                      JOIN c.instructor i
                      JOIN CourseVersion cv ON cv.id = c.currentPublishedVersionId
                      JOIN FETCH cv.course fc
                      JOIN FETCH fc.instructor fi
                      JOIN FETCH cv.category cat
                      LEFT JOIN FETCH cv.courseImageMedia img
                     WHERE f.id.studentId = :studentId
                       AND c.publicationStatus = com.skillcraft.course.CoursePublicationStatus.PUBLISHED
                       AND cv.approvalStatus = com.skillcraft.course.CourseVersionApprovalStatus.APPROVED_PUBLISHED
                       AND i.accountStatus = com.skillcraft.user.AccountStatus.ACTIVE
                     ORDER BY f.createdAt DESC
                    """,
            countQuery = """
                    SELECT COUNT(f)
                      FROM FavoriteCourse f
                      JOIN f.course c
                      JOIN c.instructor i
                      JOIN CourseVersion cv ON cv.id = c.currentPublishedVersionId
                     WHERE f.id.studentId = :studentId
                       AND c.publicationStatus = com.skillcraft.course.CoursePublicationStatus.PUBLISHED
                       AND cv.approvalStatus = com.skillcraft.course.CourseVersionApprovalStatus.APPROVED_PUBLISHED
                       AND i.accountStatus = com.skillcraft.user.AccountStatus.ACTIVE
                    """
    )
    Page<CourseVersion> findPublishedFavoriteCourseVersions(@Param("studentId") Long studentId, Pageable pageable);
}
