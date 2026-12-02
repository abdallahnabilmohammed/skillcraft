package com.skillcraft.course;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LessonRepository extends JpaRepository<Lesson, Long> {

    @EntityGraph(attributePaths = {"videoMedia"})
    List<Lesson> findByCourseVersionIdOrderByDisplayOrderAsc(Long courseVersionId);

    @EntityGraph(attributePaths = {"videoMedia"})
    List<Lesson> findByCourseVersionIdInOrderByCourseVersionIdAscDisplayOrderAsc(
            Collection<Long> courseVersionIds
    );

    @EntityGraph(attributePaths = {"videoMedia", "courseVersion", "courseVersion.course"})
    Optional<Lesson> findDetailedByIdAndCourseVersionId(Long id, Long courseVersionId);

    @Query("SELECT COALESCE(MAX(l.displayOrder), 0) FROM Lesson l WHERE l.courseVersion.id = :courseVersionId")
    int findMaxDisplayOrderByCourseVersionId(@Param("courseVersionId") Long courseVersionId);

    long countByCourseVersionId(Long courseVersionId);

    @Query("""
            SELECT l.courseVersion.id, COUNT(l)
              FROM Lesson l
             WHERE l.courseVersion.id IN :versionIds
             GROUP BY l.courseVersion.id
            """)
    List<Object[]> countLessonsByVersionIds(@Param("versionIds") Collection<Long> versionIds);

    void deleteByCourseVersionId(Long courseVersionId);
}
