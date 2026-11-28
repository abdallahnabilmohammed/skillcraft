package com.skillcraft.enrollment;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnrollmentCycleRepository extends JpaRepository<EnrollmentCycle, Long> {

    Optional<EnrollmentCycle> findByEnrollmentIdAndStatus(Long enrollmentId, EnrollmentCycleStatus status);

    Optional<EnrollmentCycle> findByEnrollmentIdAndCycleNumber(Long enrollmentId, int cycleNumber);
}
