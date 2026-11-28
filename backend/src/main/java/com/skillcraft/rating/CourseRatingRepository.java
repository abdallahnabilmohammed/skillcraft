package com.skillcraft.rating;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CourseRatingRepository extends JpaRepository<CourseRating, Long> {

    boolean existsByStudentIdAndCourseId(Long studentId, Long courseId);

    Optional<CourseRating> findByStudentIdAndCourseId(Long studentId, Long courseId);

    @Query("SELECT COUNT(r) FROM CourseRating r WHERE r.course.id = :courseId")
    long countByCourseId(@Param("courseId") Long courseId);

    @Query("SELECT SUM(CAST(r.rating AS long)) FROM CourseRating r WHERE r.course.id = :courseId")
    Long sumRatingsByCourseId(@Param("courseId") Long courseId);
}
