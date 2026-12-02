package com.skillcraft.course;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LearningMaterialRepository extends JpaRepository<LearningMaterial, Long> {

    @EntityGraph(attributePaths = {"mediaFile"})
    List<LearningMaterial> findByCourseVersionIdOrderByDisplayOrderAsc(Long courseVersionId);

    @EntityGraph(attributePaths = {"mediaFile"})
    List<LearningMaterial> findByCourseVersionIdInOrderByCourseVersionIdAscDisplayOrderAsc(
            Collection<Long> courseVersionIds
    );

    long countByCourseVersionId(Long courseVersionId);

    @EntityGraph(attributePaths = {"mediaFile"})
    Optional<LearningMaterial> findDetailedByIdAndCourseVersionId(Long id, Long courseVersionId);

    @Query("SELECT COALESCE(MAX(m.displayOrder), 0) FROM LearningMaterial m WHERE m.courseVersion.id = :courseVersionId")
    int findMaxDisplayOrderByCourseVersionId(@Param("courseVersionId") Long courseVersionId);

    void deleteByCourseVersionId(Long courseVersionId);
}
