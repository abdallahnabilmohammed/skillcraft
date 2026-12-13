package com.skillcraft.course;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles atomic cascades when a course is unpublished (FR-COURSE-07) or when a v2+ version
 * is approved (D2, FR-COURSE-06, FR-NOTIF-05).
 */
@Service
public class CourseLifecycleCascadeService {

    private final JdbcTemplate jdbcTemplate;

    public CourseLifecycleCascadeService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * FR-COURSE-07: Auto-reject all PENDING enrollments for an unpublished course, log immutable
     * enrollment history (AUTO_REJECTED_COURSE_UNPUBLISHED), and notify each student.
     * Never modifies NOT_STARTED, IN_PROGRESS, or COMPLETED enrollments.
     */
    @Transactional
    public int autoRejectPendingEnrollmentsOnUnpublish(Long courseId, Long instructorUserId, String courseName, Instant now) {
        LocalDateTime utcNow = LocalDateTime.ofInstant(now, ZoneOffset.UTC);

        List<PendingEnrollmentRow> pendingRows = jdbcTemplate.query(
                """
                SELECT id, student_id
                  FROM dbo.enrollments
                 WHERE course_id = ?
                   AND status = 'PENDING'
                """,
                (rs, rowNum) -> new PendingEnrollmentRow(rs.getLong("id"), rs.getLong("student_id")),
                courseId
        );

        int rejectedCount = 0;
        for (PendingEnrollmentRow row : pendingRows) {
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
                    row.enrollmentId()
            );

            if (updated > 0) {
                rejectedCount++;
                jdbcTemplate.update(
                        """
                        INSERT INTO dbo.enrollment_request_history (
                            enrollment_id, event_type, actor_user_id, notes, created_at
                        ) VALUES (?, 'AUTO_REJECTED_COURSE_UNPUBLISHED', ?, ?, ?)
                        """,
                        row.enrollmentId(),
                        instructorUserId,
                        "Enrollment request automatically rejected because the course was unpublished.",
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
                        row.studentId(),
                        "Enrollment Request Rejected",
                        "Your pending enrollment request for '" + courseName
                                + "' was automatically rejected because the course was unpublished.",
                        row.enrollmentId(),
                        Boolean.FALSE,
                        utcNow
                );
            }
        }
        return rejectedCount;
    }

    /**
     * D2 & FR-NOTIF-05: Upon approving a v2+ update version, recalculate progress percentage for
     * IN_PROGRESS enrollments against the new total_required_lesson_xp (re-locking Final Boss if
     * progress drops below 100.00% while preserving active cycle counters & used model slots),
     * and notify all NOT_STARTED and IN_PROGRESS students. Never modifies COMPLETED enrollments.
     */
    @Transactional
    public void migrateIncompleteEnrollmentsOnVersionUpdate(
            Long courseId,
            String courseName,
            int newTotalRequiredLessonXp,
            Instant now
    ) {
        LocalDateTime utcNow = LocalDateTime.ofInstant(now, ZoneOffset.UTC);

        // Recalculate progress_percentage for IN_PROGRESS enrollments only (never COMPLETED)
        jdbcTemplate.update(
                """
                UPDATE dbo.enrollments
                   SET progress_percentage = CASE
                           WHEN current_course_xp >= ? THEN CAST(100.00 AS DECIMAL(5,2))
                           ELSE CAST(ROUND((CAST(current_course_xp AS DECIMAL(10,2)) * 100.00) / ?, 2) AS DECIMAL(5,2))
                       END,
                       final_boss_unlocked = CASE
                           WHEN current_course_xp >= ? THEN final_boss_unlocked
                           ELSE ?
                       END,
                       updated_at = ?,
                       version = version + 1
                 WHERE course_id = ?
                   AND status = 'IN_PROGRESS'
                """,
                newTotalRequiredLessonXp,
                newTotalRequiredLessonXp,
                newTotalRequiredLessonXp,
                Boolean.FALSE,
                utcNow,
                courseId
        );

        // Notify all NOT_STARTED and IN_PROGRESS students about the updated course content
        List<Long> studentIds = jdbcTemplate.queryForList(
                """
                SELECT student_id
                  FROM dbo.enrollments
                 WHERE course_id = ?
                   AND status IN ('NOT_STARTED', 'IN_PROGRESS')
                """,
                Long.class,
                courseId
        );

        for (Long studentId : studentIds) {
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
                    ) VALUES (?, 'COURSE_CONTENT_UPDATED', ?, ?, 'COURSE', ?, ?, ?)
                    """,
                    studentId,
                    "Course Content Updated",
                    "New content has been published for '" + courseName
                            + "'. Your existing XP and progress have been preserved.",
                    courseId,
                    Boolean.FALSE,
                    utcNow
            );
        }
    }

    private record PendingEnrollmentRow(Long enrollmentId, Long studentId) {
    }
}
