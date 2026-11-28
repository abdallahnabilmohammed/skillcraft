package com.skillcraft.gradebook;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GradeAuditLogRepository extends JpaRepository<GradeAuditLog, Long> {

    @EntityGraph(attributePaths = {"actorUser"})
    List<GradeAuditLog> findByEnrollmentIdOrderByCreatedAtDesc(Long enrollmentId);

    @EntityGraph(attributePaths = {"actorUser"})
    List<GradeAuditLog> findByAttemptIdOrderByCreatedAtDesc(Long attemptId);
}
