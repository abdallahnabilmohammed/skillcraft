package com.skillcraft.admin;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InstructorDeactivationCascadeService {

    private final JdbcTemplate jdbcTemplate;

    public InstructorDeactivationCascadeService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * FR-AUTH-18: Atomically unpublish all currently PUBLISHED courses owned by the instructor,
     * auto-reject all PENDING enrollments for those courses, record immutable enrollment history,
     * and write ENROLLMENT_REJECTED in-app notifications (FR-NOTIF-02).
     * Never modifies NOT_STARTED, IN_PROGRESS, or COMPLETED enrollments.
     */
    @Transactional
    public void cascadeInstructorDeactivation(Long instructorUserId, Long adminActorId, Instant now) {
        LocalDateTime utcNow = LocalDateTime.ofInstant(now, ZoneOffset.UTC);

        // 1. Unpublish all currently PUBLISHED courses owned by this instructor
        jdbcTemplate.update(
                """
                UPDATE dbo.courses
                   SET publication_status = 'UNPUBLISHED',
                       unpublished_at = ?,
                       updated_at = ?,
                       version = version + 1
                 WHERE instructor_id = ?
                   AND publication_status = 'PUBLISHED'
                """,
                utcNow,
                utcNow,
                instructorUserId
        );

        // 2. Find all PENDING enrollments for any course owned by this instructor
        List<PendingEnrollmentRow> pendingEnrollments = jdbcTemplate.query(
                """
                SELECT e.id, e.student_id, e.course_id
                  FROM dbo.enrollments e
                  INNER JOIN dbo.courses c ON c.id = e.course_id
                 WHERE c.instructor_id = ?
                   AND e.status = 'PENDING'
                """,
                (rs, rowNum) -> new PendingEnrollmentRow(
                        rs.getLong("id"),
                        rs.getLong("student_id"),
                        rs.getLong("course_id")
                ),
                instructorUserId
        );

        for (PendingEnrollmentRow pending : pendingEnrollments) {
            int updated = jdbcTemplate.update(
                    """
                    UPDATE dbo.enrollments
                       SET status = 'REJECTED',
                           updated_at = ?,
                           version = version + 1
                     WHERE id = ?
                       AND status = 'PENDING'
                    """,
                    utcNow,
                    pending.enrollmentId()
            );

            if (updated > 0) {
                jdbcTemplate.update(
                        """
                        INSERT INTO dbo.enrollment_request_history (
                            enrollment_id, event_type, actor_user_id, notes, created_at
                        ) VALUES (?, 'AUTO_REJECTED_INSTRUCTOR_DEACTIVATED', ?, ?, ?)
                        """,
                        pending.enrollmentId(),
                        adminActorId,
                        "Enrollment request automatically rejected because the course instructor was deactivated.",
                        utcNow
                );

                jdbcTemplate.update(
                        """
                        INSERT INTO dbo.notifications (
                            recipient_user_id,
                            notification_type,
                            title,
                            message,
                            reference_entity_type,
                            reference_entity_id,
                            is_read,
                            created_at
                        ) VALUES (?, 'ENROLLMENT_REJECTED', ?, ?, 'ENROLLMENT', ?, ?, ?)
                        """,
                        pending.studentId(),
                        "Enrollment Request Rejected",
                        "Your pending enrollment request was automatically rejected because the course is no longer available.",
                        pending.enrollmentId(),
                        Boolean.FALSE,
                        utcNow
                );
            }
        }
    }

    private record PendingEnrollmentRow(Long enrollmentId, Long studentId, Long courseId) {
    }
}
