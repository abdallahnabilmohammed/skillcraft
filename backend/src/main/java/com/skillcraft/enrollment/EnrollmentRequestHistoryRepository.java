package com.skillcraft.enrollment;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnrollmentRequestHistoryRepository extends JpaRepository<EnrollmentRequestHistory, Long> {

    @EntityGraph(attributePaths = {"actorUser"})
    List<EnrollmentRequestHistory> findByEnrollmentIdOrderByCreatedAtDesc(Long enrollmentId);
}
